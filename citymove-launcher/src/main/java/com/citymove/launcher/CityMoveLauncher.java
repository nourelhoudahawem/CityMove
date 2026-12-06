package com.citymove.launcher;

import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.theme.CityMoveTheme;
import com.citymove.ui.theme.CityMoveTokens;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Central Swing dashboard for conservative, identity-checked local CityMove lifecycle control. */
public final class CityMoveLauncher extends JFrame {
    private final ProcessSupervisor supervisor;
    private final Map<ProcessSupervisor.Component,Row> rows=new EnumMap<ProcessSupervisor.Component,Row>(ProcessSupervisor.Component.class);
    private final JTextArea output=new JTextArea();
    private final JLabel globalState=new JLabel("CHECKING…");
    private final JButton startAll=new JButton("Start All",CityMoveIcons.icon(CityMoveIcons.Name.PLAY,14));
    private final JButton stopManaged=new JButton("Stop Managed Services",CityMoveIcons.icon(CityMoveIcons.Name.STOP,14));
    private final JButton refresh=new JButton("Refresh Status");
    private final JButton openLogs=new JButton("Open Logs");
    private final JButton exit=new JButton("Exit");
    private boolean busy;
    private boolean closing;
    private final Timer refreshTimer;

    public CityMoveLauncher(){this(new ProcessSupervisor());}
    CityMoveLauncher(ProcessSupervisor supervisor){
        super("CityMove Launcher");this.supervisor=supervisor;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);setMinimumSize(new Dimension(980,760));setSize(1180,880);setLocationRelativeTo(null);
        buildInterface();
        supervisor.setListener(new ProcessSupervisor.Listener(){
            @Override public void onSnapshot(ProcessSupervisor.Snapshot snapshot){SwingUtilities.invokeLater(()->updateSnapshot(snapshot));}
            @Override public void onLog(String line){appendLog(line);}
        });
        addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){finishExit();}});
        refreshTimer=new Timer(1600,e->supervisor.inspect().thenAccept(snapshot->SwingUtilities.invokeLater(()->updateSnapshot(snapshot))));refreshTimer.start();
    }

    private void buildInterface(){
        JPanel root=new JPanel(new BorderLayout(0,12));root.setBackground(CityMoveTokens.PAGE);root.setBorder(BorderFactory.createEmptyBorder(18,22,18,22));
        root.add(buildHeader(),BorderLayout.NORTH);root.add(buildMain(),BorderLayout.CENTER);root.add(buildFooter(),BorderLayout.SOUTH);setContentPane(root);
        stylePrimary(startAll,CityMoveTokens.ACCENT,Color.WHITE);stylePrimary(stopManaged,new Color(173,67,75),Color.WHITE);
        for(JButton button:new JButton[]{refresh,openLogs,exit}){button.setFocusPainted(false);button.setBackground(CityMoveTokens.SURFACE);button.setForeground(CityMoveTokens.NAVY);}
        startAll.addActionListener(e->runOperation("Start All demandé…",supervisor.startAll()));
        stopManaged.addActionListener(e->runOperation("Arrêt des seuls composants gérés demandé…",supervisor.stopManagedServices()));
        refresh.addActionListener(e->supervisor.inspect().thenAccept(snapshot->SwingUtilities.invokeLater(()->updateSnapshot(snapshot))));
        openLogs.addActionListener(e->runOperation("Ouverture du dossier des logs…",supervisor.openLogs()));
        exit.addActionListener(e->finishExit());
        output.setEditable(false);output.setLineWrap(true);output.setWrapStyleWord(true);output.setFont(CityMoveTokens.font(Font.PLAIN,12));
        output.setForeground(CityMoveTokens.TEXT_BODY_2);output.setBackground(CityMoveTokens.SUBTLE);
    }

    private JPanel buildHeader(){
        JPanel header=new JPanel(new BorderLayout(16,0));header.setBackground(CityMoveTokens.NAVY);header.setBorder(BorderFactory.createEmptyBorder(16,20,16,20));
        JPanel brand=new JPanel(new FlowLayout(FlowLayout.LEFT,12,0));brand.setOpaque(false);
        JLabel mark=new JLabel(CityMoveIcons.icon(CityMoveIcons.Name.BUS,28,CityMoveTokens.NAVY));mark.setOpaque(true);mark.setBackground(CityMoveTokens.ACCENT_BRIGHT);mark.setBorder(BorderFactory.createEmptyBorder(8,8,8,8));
        JLabel title=new JLabel("CityMove");title.setForeground(Color.WHITE);title.setFont(CityMoveTokens.font(Font.BOLD,24));brand.add(mark);brand.add(title);header.add(brand,BorderLayout.WEST);
        JPanel copy=new JPanel();copy.setOpaque(false);copy.setLayout(new BoxLayout(copy,BoxLayout.Y_AXIS));
        JLabel subtitle=new JLabel("Distributed Transport Management System");subtitle.setForeground(new Color(222,231,241));subtitle.setFont(CityMoveTokens.font(Font.PLAIN,14));
        JLabel note=new JLabel("Local services · CORBA · TCP JSON · JMS / ActiveMQ");note.setForeground(CityMoveTokens.ACCENT_LIGHT);note.setFont(CityMoveTokens.font(Font.PLAIN,11));copy.add(subtitle);copy.add(Box.createVerticalStrut(5));copy.add(note);header.add(copy,BorderLayout.CENTER);
        globalState.setForeground(Color.WHITE);globalState.setFont(CityMoveTokens.font(Font.BOLD,12));header.add(globalState,BorderLayout.EAST);return header;
    }

    private JPanel buildMain(){
        JPanel main=new JPanel(new BorderLayout(0,10));main.setOpaque(false);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));actions.setOpaque(false);actions.add(startAll);actions.add(stopManaged);actions.add(refresh);actions.add(openLogs);
        main.add(actions,BorderLayout.NORTH);
        JPanel componentList=new JPanel(new GridLayout(ProcessSupervisor.Component.values().length,1,0,7));componentList.setOpaque(false);
        for(ProcessSupervisor.Component component:ProcessSupervisor.Component.values()){
            Row row=new Row(component);rows.put(component,row);componentList.add(row.panel);
        }
        JScrollPane components=new JScrollPane(componentList);components.setBorder(BorderFactory.createEmptyBorder());components.getViewport().setBackground(CityMoveTokens.PAGE);components.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        JPanel center=new JPanel(new BorderLayout(0,8));center.setOpaque(false);center.add(sectionLabel("Services and applications"),BorderLayout.NORTH);center.add(components,BorderLayout.CENTER);
        JPanel logs=surface(new BorderLayout(0,6));logs.add(sectionLabel("Launcher activity"),BorderLayout.NORTH);JScrollPane logScroll=new JScrollPane(output);logScroll.setBorder(BorderFactory.createLineBorder(CityMoveTokens.BORDER));logScroll.setPreferredSize(new Dimension(0,112));logs.add(logScroll,BorderLayout.CENTER);
        JPanel body=new JPanel(new BorderLayout(0,10));body.setOpaque(false);body.add(center,BorderLayout.CENTER);body.add(logs,BorderLayout.SOUTH);main.add(body,BorderLayout.CENTER);return main;
    }

    private JPanel buildFooter(){JPanel footer=new JPanel(new BorderLayout());footer.setOpaque(false);JLabel hint=new JLabel("External processes are monitored only; Stop is enabled only after identity verification.");hint.setForeground(CityMoveTokens.TEXT_SECONDARY);hint.setFont(CityMoveTokens.font(Font.PLAIN,11));footer.add(hint,BorderLayout.WEST);exit.setFocusPainted(false);footer.add(exit,BorderLayout.EAST);return footer;}

    private JPanel surface(java.awt.LayoutManager layout){JPanel panel=new JPanel(layout);panel.setBackground(CityMoveTokens.SURFACE);panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(CityMoveTokens.BORDER),BorderFactory.createEmptyBorder(10,12,10,12)));return panel;}
    private JLabel sectionLabel(String text){JLabel label=new JLabel(text);label.setForeground(CityMoveTokens.NAVY);label.setFont(CityMoveTokens.font(Font.BOLD,14));return label;}
    private void stylePrimary(JButton button,Color background,Color foreground){button.setFocusPainted(false);button.setBackground(background);button.setForeground(foreground);}

    private final class Row{
        final ProcessSupervisor.Component component;final JPanel panel=surface(new BorderLayout(12,0));
        final JLabel name=new JLabel();final JLabel state=new JLabel("CHECKING…");final JLabel detail=new JLabel("Waiting for the first status check.");
        final JLabel meta=new JLabel("Port/PID · management · last check");final JButton start=new JButton("Start");final JButton stop=new JButton("Stop");
        ProcessSupervisor.ComponentStatus lastStatus;
        Row(ProcessSupervisor.Component component){
            this.component=component;name.setText(component.getLabel());name.setForeground(CityMoveTokens.NAVY);name.setFont(CityMoveTokens.font(Font.BOLD,13));
            state.setForeground(CityMoveTokens.TEXT_BODY_2);state.setFont(CityMoveTokens.font(Font.BOLD,11));
            meta.setForeground(CityMoveTokens.TEXT_SECONDARY);meta.setFont(CityMoveTokens.font(Font.PLAIN,10));
            detail.setForeground(CityMoveTokens.TEXT_SECONDARY);detail.setFont(CityMoveTokens.font(Font.PLAIN,11));
            JPanel labels=new JPanel();labels.setOpaque(false);labels.setLayout(new BoxLayout(labels,BoxLayout.Y_AXIS));labels.add(name);labels.add(Box.createVerticalStrut(4));labels.add(state);labels.add(Box.createVerticalStrut(3));labels.add(meta);labels.add(Box.createVerticalStrut(3));labels.add(detail);
            JPanel buttons=new JPanel(new GridLayout(1,2,6,0));buttons.setOpaque(false);start.setFocusPainted(false);stop.setFocusPainted(false);buttons.add(start);buttons.add(stop);
            panel.add(labels,BorderLayout.CENTER);panel.add(buttons,BorderLayout.EAST);
            start.addActionListener(e->runOperation(component.getLabel()+" démarrage demandé…",supervisor.start(component)));
            stop.addActionListener(e->runOperation(component.getLabel()+" arrêt demandé…",supervisor.stop(component)));
            start.setEnabled(false);stop.setEnabled(false);
        }
        void update(ProcessSupervisor.ComponentStatus status){
            lastStatus=status;
            state.setText(status.state+"  ·  "+status.management);meta.setText("Port "+component.getPorts()+"  ·  PID "+status.pid+"  ·  vérifié "+status.checkedAt);
            detail.setText(status.detail);detail.setToolTipText(status.detail);
            if("RUNNING".equals(status.state))state.setForeground(CityMoveTokens.ACTIVE_TEXT);
            else if("STARTING".equals(status.state))state.setForeground(CityMoveTokens.DELAYED_TEXT);
            else if("ERROR".equals(status.state))state.setForeground(CityMoveTokens.DANGER_TEXT);
            else state.setForeground(CityMoveTokens.TEXT_SECONDARY);
            start.setEnabled(!busy&&status.canStart);stop.setEnabled(!busy&&status.canStop);
            start.setToolTipText(status.canStart?"Start "+component.getLabel():"Déjà actif ou non disponible; aucun doublon ne sera lancé.");
            stop.setToolTipText(status.canStop?"Stopper uniquement l’identité gérée et vérifiée":"Arrêt désactivé pour les processus externes ou non vérifiés.");
        }
    }

    private void runOperation(String request,CompletableFuture<String> operation){
        if(busy||closing)return;setBusy(true);appendLog(request);
        operation.whenComplete((message,failure)->SwingUtilities.invokeLater(()->{
            setBusy(false);if(failure!=null){String error=usefulMessage(failure);appendLog("ERROR : "+error);}
            else appendLog(message);
        }));
    }

    private void setBusy(boolean value){busy=value;startAll.setEnabled(!value);stopManaged.setEnabled(!value);refresh.setEnabled(!value);openLogs.setEnabled(!value);for(Row row:rows.values()){
        row.start.setEnabled(!value&&row.lastStatus!=null&&row.lastStatus.canStart);row.stop.setEnabled(!value&&row.lastStatus!=null&&row.lastStatus.canStop);}}

    private void updateSnapshot(ProcessSupervisor.Snapshot snapshot){
        if(!SwingUtilities.isEventDispatchThread()){SwingUtilities.invokeLater(()->updateSnapshot(snapshot));return;}
        globalState.setText(snapshot.globalState+"  ·  "+snapshot.checkedAt);
        if("ERROR".equals(snapshot.globalState))globalState.setForeground(new Color(255,190,190));
        else if("RUNNING".equals(snapshot.globalState))globalState.setForeground(new Color(159,239,208));
        else globalState.setForeground(Color.WHITE);
        for(Map.Entry<ProcessSupervisor.Component,Row> entry:rows.entrySet())entry.getValue().update(snapshot.get(entry.getKey()));
        if(!busy){boolean canStop=false;for(ProcessSupervisor.ComponentStatus status:snapshot.components.values())canStop|=status.canStop;stopManaged.setEnabled(canStop);}
    }

    private void appendLog(String line){SwingUtilities.invokeLater(()->{output.append(line+System.lineSeparator());int excess=output.getLineCount()-100;
        if(excess>0)try{output.replaceRange("",0,output.getLineEndOffset(excess-1));}catch(javax.swing.text.BadLocationException ignored){}
        output.setCaretPosition(output.getDocument().getLength());});}

    /** Exit closes only this window. Managed and external components remain as they are. */
    private void finishExit(){if(closing)return;closing=true;refreshTimer.stop();supervisor.close();dispose();}
    private static String usefulMessage(Throwable failure){Throwable cause=failure instanceof CompletionException&&failure.getCause()!=null?failure.getCause():failure;
        while(cause.getCause()!=null&&cause.getCause()!=cause)cause=cause.getCause();String message=cause.getMessage();return message==null||message.trim().isEmpty()?cause.getClass().getSimpleName():message;}

    public static void main(String[] args){
        String version=System.getProperty("java.version");
        if(!Java8RuntimeGuard.isCompatible(version)){
            JOptionPane.showMessageDialog(null,Java8RuntimeGuard.errorMessage(version),"Java incompatible",JOptionPane.ERROR_MESSAGE);
            return;
        }
        CityMoveTheme.install();SwingUtilities.invokeLater(()->new CityMoveLauncher().setVisible(true));
    }
}
