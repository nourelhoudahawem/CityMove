package com.citymove.launcher;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Read-only Windows process and listening-socket inventory used for conservative ownership checks. */
final class WindowsProcessInspector {
    private static final String POWERSHELL = "$ErrorActionPreference='Stop';"
            + "[Console]::OutputEncoding=[Text.Encoding]::UTF8;"
            + "if(Get-Command Get-NetTCPConnection -ErrorAction SilentlyContinue){"
            + "foreach($port in @(61616,1050,9090)){"
            + "$ids=@(Get-NetTCPConnection -State Listen -LocalPort $port -ErrorAction SilentlyContinue |"
            + "Select-Object -ExpandProperty OwningProcess -Unique);"
            + "if($ids.Count -eq 0){Write-Output ('PORT|'+$port+'|')}"
            + "else{foreach($id in $ids){Write-Output ('PORT|'+$port+'|'+$id)}}}};"
            + "Get-CimInstance Win32_Process | Where-Object {$_.Name -match '^(java|orbd)\\.exe$'} | ForEach-Object {"
            + "$started=0L;try{if($_.CreationDate){$started=([DateTimeOffset]$_.CreationDate).ToUnixTimeMilliseconds()}}catch{};"
            + "$exe=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes([string]$_.ExecutablePath));"
            + "$cmd=[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes([string]$_.CommandLine));"
            + "Write-Output ('PROC|'+$_.ProcessId+'|'+$_.ParentProcessId+'|'+$started+'|'+$_.Name+'|'+$exe+'|'+$cmd)}";

    static final class ProcessRecord {
        final int pid;
        final int parentPid;
        final long startedAtMillis;
        final String name;
        final String executable;
        final String commandLine;

        ProcessRecord(int pid, int parentPid, long startedAtMillis, String name, String executable, String commandLine) {
            this.pid = pid;
            this.parentPid = parentPid;
            this.startedAtMillis = startedAtMillis;
            this.name = name;
            this.executable = executable;
            this.commandLine = commandLine;
        }
    }

    static final class Inventory {
        final Map<Integer, ProcessRecord> processes;
        final Map<Integer, Set<Integer>> listeningPids;
        final String error;

        Inventory(Map<Integer, ProcessRecord> processes, Map<Integer, Set<Integer>> listeningPids, String error) {
            this.processes = Collections.unmodifiableMap(processes);
            this.listeningPids = Collections.unmodifiableMap(listeningPids);
            this.error = error;
        }

        ProcessRecord process(int pid) { return processes.get(pid); }
        Set<Integer> listeners(int port) {
            Set<Integer> values = listeningPids.get(port);
            return values == null ? Collections.<Integer>emptySet() : values;
        }
        ProcessRecord processWithToken(String token) {
            if (token == null || token.isEmpty()) return null;
            for (ProcessRecord record : processes.values()) {
                if (record.commandLine.contains(token)) return record;
            }
            return null;
        }
    }

    Inventory inspect() {
        Process process = null;
        try {
            String systemRoot = System.getenv("SystemRoot");
            String powershell = systemRoot == null ? "powershell.exe"
                    : systemRoot + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
            process = new ProcessBuilder(powershell, "-NoProfile", "-NonInteractive", "-Command", POWERSHELL)
                    .redirectErrorStream(true).start();
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                // CIM can take several seconds on a workstation with many Java processes.
                // A short timeout made the inventory appear empty and prevented safe identity checks.
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30L);
                while (System.nanoTime() < deadline && process.isAlive()) {
                    while (reader.ready()) {
                        String line = reader.readLine();
                        if (line == null) break;
                        output.append(line).append('\n');
                    }
                    Thread.sleep(20L);
                }
                if (!process.waitFor(100L, TimeUnit.MILLISECONDS)) {
                    process.destroy();
                    return new Inventory(new LinkedHashMap<Integer, ProcessRecord>(),
                            new LinkedHashMap<Integer, Set<Integer>>(), "Windows process inventory timed out.");
                }
                String line;
                while ((line = reader.readLine()) != null) output.append(line).append('\n');
            }
            return parse(output.toString());
        } catch (Exception failure) {
            if (process != null && process.isAlive()) process.destroy();
            return new Inventory(new LinkedHashMap<Integer, ProcessRecord>(),
                    new LinkedHashMap<Integer, Set<Integer>>(), failure.getMessage());
        }
    }

    boolean requestWindowClose(int pid, String token) throws IOException, InterruptedException {
        String command = "$ErrorActionPreference='Stop';$p=Get-CimInstance Win32_Process -Filter 'ProcessId = " + pid + "';"
                + "if(!$p -or $p.CommandLine -notlike '*" + token + "*'){exit 11};"
                + "$g=Get-Process -Id " + pid + " -ErrorAction Stop;if(!$g.CloseMainWindow()){exit 12};exit 0";
        String systemRoot = System.getenv("SystemRoot");
        String powershell = systemRoot == null ? "powershell.exe"
                : systemRoot + "\\System32\\WindowsPowerShell\\v1.0\\powershell.exe";
        Process process = new ProcessBuilder(powershell, "-NoProfile", "-NonInteractive", "-Command", command)
                .redirectErrorStream(true).start();
        if (!process.waitFor(3L, TimeUnit.SECONDS)) {
            process.destroy();
            return false;
        }
        return process.exitValue() == 0;
    }

    private static Inventory parse(String output) {
        Map<Integer, ProcessRecord> processes = new LinkedHashMap<Integer, ProcessRecord>();
        Map<Integer, Set<Integer>> listeners = new LinkedHashMap<Integer, Set<Integer>>();
        for (String line : output.split("\\r?\\n")) {
            String[] fields = line.split("\\|", -1);
            try {
                if (fields.length == 3 && "PORT".equals(fields[0])) {
                    int port = Integer.parseInt(fields[1]);
                    if (!fields[2].isEmpty()) {
                        Set<Integer> ids = listeners.get(port);
                        if (ids == null) { ids = new LinkedHashSet<Integer>(); listeners.put(port, ids); }
                        ids.add(Integer.parseInt(fields[2]));
                    }
                } else if (fields.length == 7 && "PROC".equals(fields[0])) {
                    ProcessRecord record = new ProcessRecord(Integer.parseInt(fields[1]), Integer.parseInt(fields[2]),
                            Long.parseLong(fields[3]), fields[4], decode(fields[5]), decode(fields[6]));
                    processes.put(record.pid, record);
                }
            } catch (RuntimeException ignored) { /* Ignore non-record PowerShell diagnostics. */ }
        }
        return new Inventory(processes, listeners, null);
    }

    private static String decode(String value) {
        return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
    }
}
