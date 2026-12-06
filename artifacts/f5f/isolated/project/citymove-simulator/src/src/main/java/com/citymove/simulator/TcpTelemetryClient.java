package com.citymove.simulator;

import com.citymove.common.model.BusTelemetry;
import com.citymove.common.protocol.TcpJsonCodec;
import com.citymove.common.protocol.TcpResponse;
import com.citymove.common.protocol.TcpTelemetryRequest;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

/** Client d'une trame TCP CityMove. La connexion est courte et retentée au tick suivant en cas d'échec. */
final class TcpTelemetryClient {
    private final String host;
    private final int port;
    TcpTelemetryClient(String host,int port){this.host=host;this.port=port;}

    TcpResponse send(BusTelemetry telemetry) throws Exception {
        String json=TcpJsonCodec.encodeRequest(TcpTelemetryRequest.telemetry(telemetry));
        try(Socket socket=new Socket()) {
            socket.connect(new InetSocketAddress(host,port),1500);
            socket.setSoTimeout(2000);
            try(BufferedWriter writer=new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(),StandardCharsets.UTF_8));
                BufferedReader reader=new BufferedReader(new InputStreamReader(socket.getInputStream(),StandardCharsets.UTF_8))) {
                writer.write(json);writer.newLine();writer.flush();
                String response=reader.readLine();
                if(response==null)throw new java.io.IOException("Le serveur a fermé la connexion sans réponse.");
                return TcpJsonCodec.decodeResponse(response);
            }
        }
    }
}
