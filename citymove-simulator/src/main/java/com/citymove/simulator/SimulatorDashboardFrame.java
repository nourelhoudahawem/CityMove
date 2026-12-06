package com.citymove.simulator;

import com.citymove.common.config.AppConfig;
import com.citymove.common.model.BusState;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.protocol.TcpProtocol;
import com.citymove.corba.BusDTO;
import com.citymove.corba.AdminService;
import com.citymove.corba.AdminServiceHelper;
import com.citymove.corba.LineDTO;
import com.citymove.corba.PassengerService;
import com.citymove.corba.PassengerServiceHelper;
import com.citymove.corba.ScheduledTripDTO;
import com.citymove.corba.StationDTO;
import com.citymove.ui.component.AppHeader;
import com.citymove.ui.component.AppSidebar;
import com.citymove.ui.component.Card;
import com.citymove.ui.component.CityMoveButtons;
import com.citymove.ui.component.CityMoveCheckBox;
import com.citymove.ui.component.ConnectionBadge;
import com.citymove.ui.component.DataTable;
import com.citymove.ui.component.InlineMessage;
import com.citymove.ui.component.LineChip;
import com.citymove.ui.component.StatusBadge;
import com.citymove.ui.component.WrapLayout;
import com.citymove.ui.component.table.LineChipCellRenderer;
import com.citymove.ui.component.table.StatusCellRenderer;
import com.citymove.ui.dialog.CityMoveDialog;
import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.navigation.NavItem;
import com.citymove.ui.navigation.NavigationController;
import com.citymove.ui.theme.CityMoveTokens;
import org.omg.CORBA.ORB;
import org.omg.CosNaming.NamingContextExt;
import org.omg.CosNaming.NamingContextExtHelper;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Four-page operator interface for the existing local GPS and TCP simulator. */
public final class SimulatorDashboardFrame extends JFrame {
    private static final String OVERVIEW="overview", CONFIG="configuration", CONTROLS="controls", LOG="log";
    private static final int MAX_EVENTS=200;
    private final JTextField host=new JTextField(AppConfig.TCP_SERVER_HOST,10);
    private final JSpinner port=new JSpinner(new javax.swing.SpinnerNumberModel(AppConfig.TCP_SERVER_PORT,1,65535,1));
    private final JComboBox<BusChoice> busFocus=new JComboBox<BusChoice>();
    private final JSlider speedSlider=new JSlider(1,(int)TcpProtocol.MAX_REALISTIC_SPEED_KMH,30);
    private final JLabel speedValueLabel=new JLabel("30 km/h");
    private final JLabel selectionHint=new JLabel("6 of 6 selected · min 1, max 6");
    private final JPanel controlStateSlot=new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0));
    private final JLabel controlHelper=new JLabel("Select at least one bus to start.");
    private final CityMoveCheckBox acceleratedTestMode=new CityMoveCheckBox("Accelerated test mode · F5F");
    private final CityMoveCheckBox localNoScheduleMode=new CityMoveCheckBox("Local simulation without Admin schedule");
    private final JLabel movementTitle=new JLabel("BUS MOVEMENT");
    private final JPanel movementLineSlot=new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0));
    private final JLabel movementPosition=new JLabel("—"), movementSpeed=new JLabel("—"), movementNext=new JLabel("—"), movementProgress=new JLabel("—"), movementPhase=new JLabel("—");
    private final JProgressBar segmentProgress=new JProgressBar(0,100);
    private final JLabel tcpState=new JLabel("TCP disconnected"), telemetryState=new JLabel("Not transmitting"), serverValue=new JLabel("—"), lastSent=new JLabel("—"), messageCount=new JLabel("—");
    private final JPanel connectionMessage=new JPanel(new BorderLayout());
    private final JPanel backendMessage=new JPanel(new BorderLayout());
    private final JButton retryScheduleButton=CityMoveButtons.secondary("Retry Admin load");
    private final JButton startButton=CityMoveButtons.create("Start",CityMoveButtons.Kind.PRIMARY,CityMoveButtons.Size.LARGE);
    private final JButton pauseButton=CityMoveButtons.create("Pause",CityMoveButtons.Kind.SECONDARY,CityMoveButtons.Size.LARGE);
    private final JButton resumeButton=CityMoveButtons.create("Resume",CityMoveButtons.Kind.SECONDARY,CityMoveButtons.Size.LARGE);
    private final JButton stopButton=CityMoveButtons.create("Stop",CityMoveButtons.Kind.DANGER,CityMoveButtons.Size.LARGE);
    private final JButton delayButton=CityMoveButtons.secondary("Simulate delay");
    private final JButton breakdownButton=CityMoveButtons.danger("Breakdown");
    private final JButton restartButton=CityMoveButtons.secondary("Restart");
    private final JButton silenceButton=CityMoveButtons.secondary("Suspend TCP");
    private final JButton resumeTelemetryButton=CityMoveButtons.secondary("Resume TCP");
    private final JButton applySpeedButton=CityMoveButtons.create("Apply",CityMoveButtons.Kind.SECONDARY,CityMoveButtons.Size.SMALL);
    private final BusSelectionModel selectionModel=new BusSelectionModel();
    private final JTable table=new DataTable(selectionModel,34);
    private final EventModel eventModel=new EventModel();
    private final JTable eventTable=new DataTable(eventModel,30);
    private final JPanel pages=new JPanel(new CardLayout());
    private NavigationController navigationController;
    private final Map<String,JPanel> pageHosts=new LinkedHashMap<String,JPanel>();
    private final JPanel headerSlot=new JPanel(new BorderLayout());
    private final JPanel connectionCard=new Card(new BorderLayout(0,10));
    private final List<LineOption> lines=new ArrayList<LineOption>();
    private final Map<String,LineOption> lineById=new LinkedHashMap<String,LineOption>();
    private final Map<String,String> stationNames=new LinkedHashMap<String,String>();
    private final Map<String,String> backendBusStatus=new LinkedHashMap<String,String>();
    private final Map<String,String> backendBusLine=new LinkedHashMap<String,String>();
    private final Map<String,BusRoute> backendBusProfiles=new LinkedHashMap<String,BusRoute>();
    private final Map<String,List<ScheduledTripPlan>> scheduledTripsByBus=new LinkedHashMap<String,List<ScheduledTripPlan>>();
    private BusFleetSimulator simulator;
    private AppSidebar sidebar;
    private SimulatedBus focusedBus;
    private String lastSyncedBusId;
    private String lastHeaderKey;
    private boolean closing, corbaAvailable;
    private boolean scheduleRefreshPending;
    private boolean backendLoadPending;
    private long lastBackendLoadAttemptMillis;
    private final ScheduleLoadState scheduleLoadState=new ScheduleLoadState();
    private Boolean previousTcpConnected;
    private String lastTelemetryRejection;
    private String selectedPage=OVERVIEW;
    private Timer refreshTimer;

    public SimulatorDashboardFrame(){
        super("CityMove | Bus Simulator");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);setMinimumSize(new Dimension(1080,700));setSize(1440,900);setLocationRelativeTo(null);
        BusRoute[] seeded=BusRoute.seededRoutes();
        for(BusRoute route:seeded)if(!lineById.containsKey(route.lineId)){
            String[] ids=route.stationIds.clone();
            List<String> names=new ArrayList<String>();for(String id:ids)names.add(id);
            addLine(new LineOption(route.lineId,route.lineId,ids,names,null,route.lineId));
        }
        selectionModel.updateLineOptions();
        configureSelectionTable();
        configureEventTable();
        backendMessage.setOpaque(false);backendMessage.setVisible(false);
        connectionMessage.setOpaque(false);connectionMessage.setVisible(false);
        movementLineSlot.setOpaque(false);
        speedValueLabel.setFont(CityMoveTokens.font(Font.BOLD,13));speedValueLabel.setForeground(CityMoveTokens.NAVY);
        speedValueLabel.setPreferredSize(new Dimension(56,24));
        speedSlider.addChangeListener(e->{speedValueLabel.setText(speedSlider.getValue()+" km/h");applySpeedButton.setEnabled(focusedBus!=null&&simulator!=null&&simulator.isRunning()&&speedSlider.getValue()!=Math.round((float)focusedBus.getSpeedKmh()));});
        JPanel workspace=new JPanel(new BorderLayout());workspace.add(headerSlot,BorderLayout.NORTH);
        JPanel content=new JPanel(new BorderLayout());content.setBackground(CityMoveTokens.PAGE);content.setBorder(BorderFactory.createEmptyBorder(20,24,24,24));content.add(pages,BorderLayout.CENTER);
        workspace.add(content,BorderLayout.CENTER);
        List<NavItem> nav=Arrays.asList(new NavItem(OVERVIEW,"Simulation Overview",CityMoveIcons.Name.OVERVIEW),new NavItem(CONFIG,"Bus Configuration",CityMoveIcons.Name.BUS),new NavItem(CONTROLS,"Simulation Controls",CityMoveIcons.Name.PLAY),new NavItem(LOG,"Event Log",CityMoveIcons.Name.LIST));
        sidebar=new AppSidebar("CityMove","Bus Simulator",nav,OVERVIEW,this::showPage);
        JPanel root=new JPanel(new BorderLayout());root.add(sidebar,BorderLayout.WEST);root.add(workspace,BorderLayout.CENTER);setContentPane(root);
        navigationController=new NavigationController(pages,(CardLayout)pages.getLayout());
        for(String id:Arrays.asList(OVERVIEW,CONFIG,CONTROLS,LOG)){JPanel host=new JPanel(new BorderLayout());host.setOpaque(false);pageHosts.put(id,host);navigationController.addPage(id,host);}
        showPage(OVERVIEW);
        replaceHeader(true);
        startButton.addActionListener(e->startSimulation());pauseButton.addActionListener(e->pauseSimulation());resumeButton.addActionListener(e->resumeSimulation());stopButton.addActionListener(e->stopSimulation(false));
        delayButton.addActionListener(e->toggleDelay());breakdownButton.addActionListener(e->breakDown());restartButton.addActionListener(e->restartBus());silenceButton.addActionListener(e->setTelemetry(false));resumeTelemetryButton.addActionListener(e->setTelemetry(true));applySpeedButton.addActionListener(e->applySpeed());
        table.getSelectionModel().addListSelectionListener(e->{if(!e.getValueIsAdjusting()){int row=table.getSelectedRow();if(row>=0){focusedBus=selectionModel.busAt(row);if(focusedBus==null&&!simulatorRunning())focusedBus=new SimulatedBus(selectionModel.route(row),30.0);refreshView();}}});
        busFocus.addActionListener(e->{BusChoice choice=(BusChoice)busFocus.getSelectedItem();if(choice!=null){focusedBus=choice.bus;refreshView();}});
        retryScheduleButton.addActionListener(e->loadBackendLines(true));
        updateControls();refreshTimer=new Timer(500,e->{refreshView();if(!backendLoadPending
                &&scheduleLoadState.status()==ScheduleLoadState.Status.UNAVAILABLE
                &&System.currentTimeMillis()-lastBackendLoadAttemptMillis>=15000L)loadBackendLines(false);});refreshTimer.start();
        addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){closeWindow();}});
        loadBackendLines(true);
    }

    private void configureSelectionTable(){
        table.setRowHeight(34);table.setFillsViewportHeight(true);table.setShowVerticalLines(false);table.setShowHorizontalLines(true);
        table.setGridColor(CityMoveTokens.ROW_LINE);table.setSelectionBackground(CityMoveTokens.ACCENT_TINT);
        table.setFont(CityMoveTokens.font(Font.PLAIN,13));table.getTableHeader().setReorderingAllowed(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(36);table.getColumnModel().getColumn(0).setMaxWidth(40);
        table.getColumnModel().getColumn(1).setPreferredWidth(90);table.getColumnModel().getColumn(1).setMinWidth(80);table.getColumnModel().getColumn(1).setMaxWidth(110);
        table.getColumnModel().getColumn(2).setPreferredWidth(190);table.getColumnModel().getColumn(2).setMinWidth(130);
        table.getColumnModel().getColumn(3).setPreferredWidth(130);table.getColumnModel().getColumn(3).setMinWidth(110);table.getColumnModel().getColumn(3).setMaxWidth(160);
        table.getColumnModel().getColumn(2).setCellEditor(new LineEditor());
        table.getColumnModel().getColumn(0).setCellRenderer(new SelectionCheckRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new BusSelectionIdRenderer());
        table.getColumnModel().getColumn(2).setCellRenderer(new LineChipCellRenderer(v->{if(v instanceof LineOption){LineOption line=(LineOption)v;return new LineChip(line.label,line.number());}return null;}));
        table.getColumnModel().getColumn(3).setCellRenderer(new StatusCellRenderer(v->{String value=v==null?"—":String.valueOf(v);return new StatusBadge(value,toneForState(value));}));
    }

    private void configureEventTable(){
        eventTable.setRowHeight(30);eventTable.setFillsViewportHeight(true);eventTable.setShowVerticalLines(false);eventTable.setShowHorizontalLines(true);
        eventTable.setGridColor(CityMoveTokens.ROW_LINE);eventTable.setFont(CityMoveTokens.font(Font.PLAIN,13));
        eventTable.getTableHeader().setReorderingAllowed(false);eventTable.setAutoResizeMode(JTable.AUTO_RESIZE_LAST_COLUMN);
        eventTable.getColumnModel().getColumn(0).setPreferredWidth(92);eventTable.getColumnModel().getColumn(0).setMinWidth(80);eventTable.getColumnModel().getColumn(0).setMaxWidth(110);
        eventTable.getColumnModel().getColumn(1).setPreferredWidth(84);eventTable.getColumnModel().getColumn(1).setMinWidth(70);eventTable.getColumnModel().getColumn(1).setMaxWidth(110);
        eventTable.getColumnModel().getColumn(2).setPreferredWidth(210);eventTable.getColumnModel().getColumn(2).setMinWidth(165);
        eventTable.getColumnModel().getColumn(3).setPreferredWidth(420);
        eventTable.getColumnModel().getColumn(2).setCellRenderer(new EventCellRenderer());
    }

    private JPanel overviewPage(){
        table.setPreferredScrollableViewportSize(new Dimension(420,140));
        eventTable.setPreferredScrollableViewportSize(new Dimension(420,98));
        OverviewContainer canvas=new OverviewContainer();
        JPanel top=new JPanel(new GridBagLayout());top.setOpaque(false);
        JPanel selection=busSelectionCard(true), controls=simulationControlCard();
        controls.setPreferredSize(new Dimension(356,192));controls.setMinimumSize(new Dimension(336,178));
        GridBagConstraints c=new GridBagConstraints();c.gridy=0;c.fill=GridBagConstraints.BOTH;c.weightx=1;c.weighty=1;c.insets=new Insets(0,0,0,12);
        top.add(selection,c);
        c.gridx=1;c.weightx=0;c.insets=new Insets(0,0,0,0);top.add(controls,c);

        JPanel middle=new JPanel(new GridBagLayout());middle.setOpaque(false);
        JPanel movement=movementCard(), events=eventControlsCard(true), connection=connectionCard();
        movement.setMinimumSize(new Dimension(214,224));
        events.setMinimumSize(new Dimension(258,224));
        connection.setPreferredSize(new Dimension(234,224));connection.setMinimumSize(new Dimension(216,216));
        c=new GridBagConstraints();c.gridy=0;c.fill=GridBagConstraints.BOTH;c.weighty=1;c.weightx=1.0;c.insets=new Insets(0,0,0,12);
        middle.add(movement,c);
        c.gridx=1;c.weightx=1.18;c.insets=new Insets(0,0,0,12);middle.add(events,c);
        c.gridx=2;c.weightx=0;c.insets=new Insets(0,0,0,0);middle.add(connection,c);

        JPanel log=eventLogCard(false);

        c=new GridBagConstraints();c.gridx=0;c.fill=GridBagConstraints.BOTH;c.weightx=1;
        c.gridy=0;c.weighty=0.31;c.insets=new Insets(0,0,10,0);canvas.add(top,c);
        c.gridy=1;c.weighty=0.45;c.insets=new Insets(0,0,10,0);canvas.add(middle,c);
        c.gridy=2;c.weighty=0.24;c.insets=new Insets(0,0,0,0);canvas.add(log,c);

        JScrollPane scroll=new JScrollPane(canvas,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());scroll.setOpaque(false);scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        scroll.getViewport().addComponentListener(new java.awt.event.ComponentAdapter(){
            @Override public void componentResized(java.awt.event.ComponentEvent e){canvas.revalidate();}
        });
        JPanel wrapper=new JPanel(new BorderLayout());wrapper.setOpaque(false);wrapper.add(scroll,BorderLayout.CENTER);
        return wrapper;
    }
    private JPanel configurationPage(){table.setPreferredScrollableViewportSize(new Dimension(420,400));JPanel p=new JPanel(new BorderLayout(0,16));p.setOpaque(false);p.add(busSelectionCard(false),BorderLayout.CENTER);return p;}
    private JPanel controlsPage(){
        JPanel p=new JPanel(new GridBagLayout());p.setOpaque(false);
        JPanel topRow=new JPanel(new GridBagLayout());topRow.setOpaque(false);
        JPanel controls=simulationControlCard();controls.setPreferredSize(new Dimension(440,196));controls.setMinimumSize(new Dimension(340,188));
        GridBagConstraints tc=new GridBagConstraints();tc.gridx=0;tc.gridy=0;tc.anchor=GridBagConstraints.WEST;tc.fill=GridBagConstraints.VERTICAL;tc.weightx=0;topRow.add(controls,tc);
        JPanel spacer=new JPanel();spacer.setOpaque(false);tc.gridx=1;tc.weightx=1;tc.fill=GridBagConstraints.BOTH;topRow.add(spacer,tc);
        JPanel row=new JPanel(new GridLayout(1,2,16,0));row.setOpaque(false);row.add(eventControlsCard(false));row.add(connectionCard());
        int cardH=Math.max(252,row.getPreferredSize().height);
        row.setPreferredSize(new Dimension(760,cardH));row.setMinimumSize(new Dimension(540,cardH));
        GridBagConstraints pc=new GridBagConstraints();pc.gridx=0;pc.weightx=1;pc.fill=GridBagConstraints.HORIZONTAL;pc.anchor=GridBagConstraints.NORTH;
        pc.gridy=0;pc.weighty=0;pc.insets=new Insets(0,0,16,0);p.add(topRow,pc);
        pc.gridy=1;pc.weighty=0;pc.insets=new Insets(0,0,0,0);p.add(row,pc);
        JPanel vSpacer=new JPanel();vSpacer.setOpaque(false);
        pc.gridy=2;pc.weighty=1;pc.fill=GridBagConstraints.BOTH;p.add(vSpacer,pc);
        return p;
    }
    private JPanel logPage(){eventTable.setPreferredScrollableViewportSize(new Dimension(420,420));JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);p.add(eventLogCard(true),BorderLayout.CENTER);return p;}

    private JPanel busSelectionCard(boolean compact){
        Card card=new Card(new BorderLayout(0,10));card.add(cardHeading("BUS SELECTION",selectionHint),BorderLayout.NORTH);
        JScrollPane scroll=new JScrollPane(table);scroll.setBorder(BorderFactory.createLineBorder(CityMoveTokens.BORDER));
        if(compact)scroll.setMinimumSize(new Dimension(320,108));
        card.add(scroll,BorderLayout.CENTER);
        JPanel footer=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));footer.setOpaque(false);
        JLabel focusLabel=new JLabel("Focused bus");focusLabel.setFont(CityMoveTokens.font(Font.BOLD,13));focusLabel.setForeground(CityMoveTokens.NAVY);
        footer.add(focusLabel);footer.add(busFocus);
        JPanel bottom=new JPanel(new BorderLayout(0,6));bottom.setOpaque(false);bottom.add(footer,BorderLayout.NORTH);bottom.add(backendMessage,BorderLayout.CENTER);
        card.add(bottom,BorderLayout.SOUTH);
        if(compact)card.setMinimumSize(new Dimension(296,178));
        return card;
    }
    private JPanel simulationControlCard(){
        Card card=new Card(new BorderLayout(0,8));controlStateSlot.setOpaque(false);updateStateBadge();card.add(cardHeading("SIMULATION CONTROLS",controlStateSlot),BorderLayout.NORTH);
        JPanel buttons=new JPanel(new GridLayout(2,2,8,8));buttons.setOpaque(false);styleAction(startButton,CityMoveIcons.Name.PLAY);styleAction(pauseButton,CityMoveIcons.Name.PAUSE);styleAction(resumeButton,CityMoveIcons.Name.PLAY);styleAction(stopButton,CityMoveIcons.Name.STOP);buttons.add(startButton);buttons.add(pauseButton);buttons.add(resumeButton);buttons.add(stopButton);card.add(buttons,BorderLayout.CENTER);
        controlHelper.setForeground(CityMoveTokens.TEXT_SECONDARY);controlHelper.setFont(CityMoveTokens.font(Font.PLAIN,12));
        JPanel footer=new JPanel();footer.setOpaque(false);footer.setLayout(new BoxLayout(footer,BoxLayout.Y_AXIS));
        acceleratedTestMode.setToolTipText("Requires six F5F-TEST scheduled trips on a separate test server; movement is accelerated 60×.");
        acceleratedTestMode.addActionListener(e->updateControls());
        localNoScheduleMode.setToolTipText("Explicit local movement without Admin courses. This does not validate scheduled service.");
        localNoScheduleMode.addActionListener(e->updateControls());
        footer.add(acceleratedTestMode);footer.add(localNoScheduleMode);footer.add(controlHelper);card.add(footer,BorderLayout.SOUTH);return card;
    }
    private JPanel movementCard(){
        Card card=new Card(new BorderLayout(0,6));
        movementTitle.setForeground(CityMoveTokens.TEXT_SECONDARY);movementTitle.setFont(CityMoveTokens.font(Font.BOLD,12));
        JPanel heading=new ResponsiveHeader(movementTitle,movementLineSlot);
        card.add(heading,BorderLayout.NORTH);
        JPanel body=new JPanel();body.setOpaque(false);body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));
        JPanel route=new RouteStrip();route.setPreferredSize(new Dimension(200,58));route.setMinimumSize(new Dimension(120,58));route.setMaximumSize(new Dimension(Integer.MAX_VALUE,62));
        body.add(route);body.add(Box.createVerticalStrut(4));
        JPanel values=new JPanel(new GridLayout(2,2,8,4));values.setOpaque(false);
        values.add(keyValue("Position",movementPosition));values.add(keyValue("Speed (km/h)",movementSpeed));values.add(keyValue("Next station",movementNext));
        JPanel progress=keyValue("Segment progress",movementProgress);segmentProgress.setPreferredSize(new Dimension(100,6));segmentProgress.setBorderPainted(false);segmentProgress.setOpaque(false);segmentProgress.setForeground(CityMoveTokens.ACCENT);segmentProgress.setBackground(CityMoveTokens.BORDER);progress.add(segmentProgress,BorderLayout.SOUTH);values.add(progress);
        body.add(values);
        body.add(Box.createVerticalStrut(4));
        JPanel phaseRow=new JPanel(new BorderLayout(8,0));phaseRow.setOpaque(false);
        JLabel phaseLbl=new JLabel("Phase");phaseLbl.setForeground(CityMoveTokens.TEXT_SECONDARY);phaseLbl.setFont(CityMoveTokens.font(Font.PLAIN,12));
        movementPhase.setForeground(CityMoveTokens.NAVY);movementPhase.setFont(CityMoveTokens.font(Font.BOLD,13));movementPhase.setHorizontalAlignment(SwingConstants.RIGHT);
        phaseRow.add(phaseLbl,BorderLayout.WEST);phaseRow.add(movementPhase,BorderLayout.CENTER);
        phaseRow.setMaximumSize(new Dimension(Integer.MAX_VALUE,22));
        body.add(phaseRow);
        card.add(body,BorderLayout.CENTER);return card;
    }
    private JPanel eventControlsCard(boolean compact){
        Card card=new Card(new BorderLayout(0,8));card.add(cardHeading("SIMULATION EVENTS",null),BorderLayout.NORTH);
        JPanel rows=new JPanel(new GridBagLayout());rows.setOpaque(false);
        GridBagConstraints rc=new GridBagConstraints();rc.gridx=0;rc.fill=GridBagConstraints.HORIZONTAL;rc.weightx=1;rc.weighty=1;
        rc.gridy=0;rows.add(eventRow("Speed",speedControls(compact),compact),rc);
        JPanel delayWrap=new JPanel(new BorderLayout());delayWrap.setOpaque(false);delayWrap.add(delayButton,BorderLayout.WEST);
        rc.gridy=1;rows.add(eventRow("Delay",delayWrap,compact),rc);
        JPanel faults=new JPanel(new GridLayout(1,2,6,0));faults.setOpaque(false);faults.add(breakdownButton);faults.add(restartButton);
        rc.gridy=2;rows.add(eventRow("Breakdown",faults,compact),rc);
        JPanel telemetry=new JPanel(new GridLayout(1,2,6,0));telemetry.setOpaque(false);telemetry.add(silenceButton);telemetry.add(resumeTelemetryButton);
        rc.gridy=3;rows.add(eventRow("Telemetry",telemetry,compact),rc);
        card.add(rows,BorderLayout.CENTER);return card;
    }
    private JPanel speedControls(boolean compact){
        JPanel p=new JPanel(new GridBagLayout());p.setOpaque(false);
        speedSlider.setOpaque(false);speedSlider.setMinimumSize(new Dimension(44,24));speedSlider.setPreferredSize(new Dimension(compact?58:96,24));
        GridBagConstraints sc=new GridBagConstraints();sc.gridy=0;
        sc.gridx=0;sc.weightx=1;sc.fill=GridBagConstraints.HORIZONTAL;sc.insets=new Insets(0,0,0,4);p.add(speedSlider,sc);
        sc.gridx=1;sc.weightx=0;sc.fill=GridBagConstraints.NONE;sc.insets=new Insets(0,0,0,6);p.add(speedValueLabel,sc);
        sc.gridx=2;sc.weightx=0;sc.insets=new Insets(0,0,0,0);p.add(applySpeedButton,sc);
        return p;
    }
    private JPanel connectionCard(){
        connectionCard.removeAll();connectionCard.add(cardHeading("CONNECTION",null),BorderLayout.NORTH);
        JPanel rows=new JPanel(new GridLayout(5,1,0,0));rows.setOpaque(false);
        rows.add(connectionRow("TCP status",tcpState));
        rows.add(connectionRow("Telemetry",telemetryState));
        rows.add(connectionRow("Server",serverValue));
        rows.add(connectionRow("Last position sent",lastSent));
        rows.add(connectionRow("Messages sent",messageCount));
        connectionCard.add(rows,BorderLayout.CENTER);
        connectionMessage.setOpaque(false);connectionCard.add(connectionMessage,BorderLayout.SOUTH);return connectionCard;
    }
    private JPanel eventLogCard(boolean full){
        Card card=new Card(new BorderLayout(0,8));
        JLabel hint=new JLabel("Most recent first");hint.setFont(CityMoveTokens.font(Font.PLAIN,12));hint.setForeground(CityMoveTokens.TEXT_SECONDARY);
        card.add(cardHeading("EVENT LOG",hint),BorderLayout.NORTH);
        JScrollPane scroll=new JScrollPane(eventTable);scroll.setBorder(BorderFactory.createLineBorder(CityMoveTokens.BORDER));
        card.add(scroll,BorderLayout.CENTER);
        if(!full)card.setMinimumSize(new Dimension(380,104));
        return card;
    }
    private JPanel eventRow(String name,Component control,boolean compact){
        JPanel p=new JPanel(new GridBagLayout());p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(4,0,4,0)));
        int labelW=compact?74:86;
        JLabel label=new JLabel(name);label.setFont(CityMoveTokens.font(Font.BOLD,13));label.setForeground(CityMoveTokens.NAVY);label.setPreferredSize(new Dimension(labelW,28));label.setMinimumSize(new Dimension(labelW,28));
        GridBagConstraints c=new GridBagConstraints();c.gridx=0;c.gridy=0;c.anchor=GridBagConstraints.WEST;c.insets=new Insets(0,0,0,6);p.add(label,c);
        c.gridx=1;c.weightx=1;c.fill=GridBagConstraints.HORIZONTAL;c.insets=new Insets(0,0,0,0);p.add(control,c);
        return p;
    }
    private JPanel connectionRow(String name,JLabel value){
        JPanel p=new JPanel(new BorderLayout(8,0));p.setOpaque(false);
        p.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(6,0,6,0)));
        JLabel label=new JLabel(name);label.setForeground(CityMoveTokens.TEXT_SECONDARY);label.setFont(CityMoveTokens.font(Font.PLAIN,13));
        value.setFont(CityMoveTokens.font(Font.BOLD,13));value.setHorizontalAlignment(SwingConstants.RIGHT);
        p.add(label,BorderLayout.WEST);p.add(value,BorderLayout.CENTER);return p;
    }
    private JPanel keyValue(String name,JLabel value){JPanel p=new JPanel(new BorderLayout(4,2));p.setOpaque(false);JLabel label=new JLabel(name);label.setForeground(CityMoveTokens.TEXT_SECONDARY);label.setFont(CityMoveTokens.font(Font.PLAIN,12));value.setForeground(CityMoveTokens.NAVY);value.setFont(CityMoveTokens.font(Font.BOLD,14));p.add(label,BorderLayout.NORTH);p.add(value,BorderLayout.CENTER);return p;}
    private JPanel cardHeading(String title,Component right){JPanel p=new JPanel(new BorderLayout(8,0));p.setOpaque(false);JLabel label=new JLabel(title);label.setForeground(CityMoveTokens.TEXT_SECONDARY);label.setFont(CityMoveTokens.font(Font.BOLD,12));p.add(label,BorderLayout.WEST);if(right!=null)p.add(right,BorderLayout.EAST);return p;}
    private void styleAction(JButton button,CityMoveIcons.Name icon){button.setIcon(CityMoveIcons.icon(icon,14,button.getForeground()));button.setIconTextGap(7);button.setHorizontalAlignment(SwingConstants.CENTER);}

    private void showPage(String id){selectedPage=id;for(JPanel host:pageHosts.values())host.removeAll();JPanel host=pageHosts.get(id);if(host!=null)host.add(buildPage(id),BorderLayout.CENTER);navigationController.show(id);if(sidebar!=null)sidebar.setActive(id);replaceHeader(true);pages.revalidate();pages.repaint();}
    private JPanel buildPage(String id){if(CONFIG.equals(id))return configurationPage();if(CONTROLS.equals(id))return controlsPage();if(LOG.equals(id))return logPage();return overviewPage();}
    private void replaceHeader(){replaceHeader(false);}
    private void replaceHeader(boolean force){
        boolean tcp=simulator!=null&&simulator.isTcpConnected();
        String state=simulationState();
        String key=selectedPage+"|"+state+"|"+tcp;
        if(!force&&key.equals(lastHeaderKey))return;
        lastHeaderKey=key;
        headerSlot.removeAll();
        JPanel right=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));
        right.add(new StatusBadge(state,simulationTone()));
        right.add(new ConnectionBadge(tcp?ConnectionBadge.State.CONNECTED:ConnectionBadge.State.DISCONNECTED,tcp?"TCP connected":"TCP disconnected"));
        String title=selectedPage.equals(CONFIG)?"Bus Configuration":selectedPage.equals(CONTROLS)?"Simulation Controls":selectedPage.equals(LOG)?"Event Log":"Simulation Overview";
        headerSlot.add(new AppHeader(title,"Virtual buses · telemetry sent to the server over TCP",right),BorderLayout.CENTER);headerSlot.revalidate();headerSlot.repaint();
    }
    private void updateControls(){boolean running=simulator!=null&&simulator.isRunning(),paused=running&&simulator.isPaused();int selected=selectionModel.selectedCount();startButton.setEnabled(!running&&selected>0);pauseButton.setEnabled(running&&!paused);resumeButton.setEnabled(paused);stopButton.setEnabled(running);boolean events=running&&focusedBus!=null;delayButton.setEnabled(events);breakdownButton.setEnabled(events&&focusedBus.telemetry().getStatus()!=BusState.EN_PANNE);restartButton.setEnabled(events&&focusedBus.telemetry().getStatus()==BusState.EN_PANNE);silenceButton.setEnabled(events&&focusedBus.isTelemetryEnabled());resumeTelemetryButton.setEnabled(events&&!focusedBus.isTelemetryEnabled());speedSlider.setEnabled(events);applySpeedButton.setEnabled(events&&focusedBus!=null&&speedSlider.getValue()!=Math.round((float)focusedBus.getSpeedKmh()));table.setEnabled(!running);busFocus.setEnabled(true);acceleratedTestMode.setEnabled(!running);localNoScheduleMode.setEnabled(!running);selectionHint.setText(selected+" of "+Math.min(selectionModel.getRowCount(),6)+" selected · min 1, max 6");controlHelper.setText(localNoScheduleMode.isSelected()?"Explicit local mode · no scheduled Admin trip is used.":acceleratedTestMode.isSelected()?"F5F isolated schedules only · 60× movement; normal schedules never accelerated.":selected==0?"Select at least one bus.":"Choose a bus to configure simulation events.");updateStateBadge();}
    private void updateStateBadge(){controlStateSlot.removeAll();controlStateSlot.add(new StatusBadge(simulationState(),simulationTone()));controlStateSlot.revalidate();controlStateSlot.repaint();}
    private String simulationState(){if(simulator==null||!simulator.isRunning())return"Simulation stopped";return simulator.isPaused()?"Simulation paused":"Simulation running";}
    private StatusBadge.Tone simulationTone(){if(simulator==null||!simulator.isRunning())return StatusBadge.Tone.OFFLINE;return simulator.isPaused()?StatusBadge.Tone.DELAYED:StatusBadge.Tone.ACTIVE;}

    private void startSimulation(){
        if(simulator!=null&&simulator.isRunning()||scheduleRefreshPending)return;
        List<BusRoute> routes=new ArrayList<BusRoute>();
        for(int i=0;i<selectionModel.getRowCount();i++)if(selectionModel.selected(i))routes.add(selectionModel.route(i));
        if(routes.isEmpty())return;
        if(localNoScheduleMode.isSelected()){
            setBackendMessage("MODE LOCAL EXPLICITE · aucune course Admin chargée; simulation de parcours libre.");
            launchSimulation(routes,Collections.<String,List<ScheduledTripPlan>>emptyMap());return;
        }
        if(backendLoadPending||!scheduleLoadState.begin(System.currentTimeMillis(),15000L,true)){
            showInline("Chargement Admin déjà en cours; attendez sa fin avant de démarrer.");return;
        }
        scheduleRefreshPending=true;setPlanningStatus();
        updateControls();new SwingWorker<Map<String,List<ScheduledTripPlan>>,Void>(){
            protected Map<String,List<ScheduledTripPlan>> doInBackground()throws Exception{return fetchScheduledTrips(routes);}
            protected void done(){scheduleRefreshPending=false;try{
                Map<String,List<ScheduledTripPlan>> plans=get();List<String> selectedBusIds=new ArrayList<String>();
                scheduledTripsByBus.clear();scheduledTripsByBus.putAll(plans);
                scheduleLoadState.loaded(countPlans(plans),System.currentTimeMillis());setPlanningStatus();
                if(!scheduleLoadState.canStartScheduled())throw new IllegalStateException("Le serveur Admin est accessible, mais aucune course planifiée n’est disponible.");
                for(BusRoute route:routes)selectedBusIds.add(route.id);
                String missing=ScheduleLoadState.missingBusAssignments(selectedBusIds,plans);
                if(missing.length()>0)throw new IllegalStateException("Aucune course Admin valide pour : "+missing);
                launchSimulation(routes,plans);
            }catch(Exception ex){Throwable cause=ex.getCause()==null?ex:ex.getCause();
                if(scheduleLoadState.status()==ScheduleLoadState.Status.LOADING){scheduleLoadState.unavailable(cause.getMessage());setPlanningStatus();}
                showInline("Simulation non démarrée : "+cause.getMessage());updateControls();}}
        }.execute();
    }
    private Map<String,List<ScheduledTripPlan>> fetchScheduledTrips(List<BusRoute> selectedRoutes)throws Exception{
        ORB orb=ORB.init(new String[]{"-ORBInitialHost",AppConfig.corbaInitialHost(),"-ORBInitialPort",String.valueOf(AppConfig.corbaInitialPort())},null);
        try{NamingContextExt naming=NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));AdminService admin=AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));
            ScheduledTripDTO[] dtos=admin.listScheduledTrips();Map<String,List<ScheduledTripPlan>> result=new LinkedHashMap<String,List<ScheduledTripPlan>>();
            if(dtos!=null)for(ScheduledTripDTO dto:dtos){if(dto==null||dto.busId==null||dto.busId.trim().isEmpty())continue;ScheduledTripPlan plan=ScheduledTripPlan.fromDto(dto);BusRoute exact=null;for(BusRoute route:selectedRoutes)if(route.id.equals(plan.busId)){exact=route;break;}if(exact!=null){plan.validateAgainst(exact);List<ScheduledTripPlan> trips=result.get(plan.busId);if(trips==null){trips=new ArrayList<ScheduledTripPlan>();result.put(plan.busId,trips);}trips.add(plan);}}
            return result;
        }finally{orb.destroy();}
    }
    private void launchSimulation(List<BusRoute> routes,Map<String,List<ScheduledTripPlan>> plans){
        try{SimulationPace pace=acceleratedTestMode.isSelected()?SimulationPace.ACCELERATED_TEST:SimulationPace.NORMAL;
            if(pace==SimulationPace.ACCELERATED_TEST)validateAcceleratedTestTarget(routes,plans);
            String previousFocus=focusedBus==null?null:focusedBus.getId();simulator=new BusFleetSimulator(routes,host.getText().trim(),(Integer)port.getValue(),1000L,plans,pace,(bus,message)->SwingUtilities.invokeLater(()->onFleetTick(bus,message)));
            simulator.start();selectionModel.setActiveBuses(simulator.getBuses());focusedBus=simulator.getBuses().get(0);if(previousFocus!=null)for(SimulatedBus bus:simulator.getBuses())if(previousFocus.equals(bus.getId()))focusedBus=bus;fillBusFocus();record("All","Simulation started",routes.size()+" bus(es)",StatusBadge.Tone.INFO);refreshView();
        }catch(IllegalArgumentException ex){showInline(ex.getMessage());updateControls();}
    }
    private void validateAcceleratedTestTarget(List<BusRoute> routes,Map<String,List<ScheduledTripPlan>> plans){
        if(routes.size()!=BusFleetSimulator.MAX_SIMULATED_BUSES)
            throw new IllegalArgumentException("Le mode accéléré exige les six bus du banc F5F isolé.");
        if(!"f5f-isolated-test".equals(System.getProperty("citymove.profile")))
            throw new IllegalArgumentException("Mode accéléré refusé : lancez le Simulator avec le profil f5f-isolated-test.");
        String tcpHost=host.getText().trim();
        if(!"localhost".equalsIgnoreCase(tcpHost)&&!"127.0.0.1".equals(tcpHost))
            throw new IllegalArgumentException("Mode accéléré refusé hors de la machine locale isolée.");
        if(AppConfig.corbaInitialPort()==AppConfig.ORBD_PORT||(Integer)port.getValue()==AppConfig.TCP_SERVER_PORT)
            throw new IllegalArgumentException("Mode accéléré refusé sur les ports CityMove partagés; configurez des ports CORBA et TCP isolés.");
        for(BusRoute route:routes){List<ScheduledTripPlan> assigned=plans==null?null:plans.get(route.id);
            if(assigned==null||assigned.isEmpty())throw new IllegalArgumentException("Mode accéléré refusé : course F5F-TEST absente pour "+route.id+".");
            for(ScheduledTripPlan plan:assigned)if(!plan.tripId.startsWith("F5F-TEST-"))
                throw new IllegalArgumentException("Mode accéléré refusé : "+route.id+" n'utilise pas une course F5F-TEST isolée.");
        }
    }
    private void pauseSimulation(){if(simulator==null)return;simulator.pause();record(focusedId(),"Simulation paused","Movement paused; TCP telemetry continues",StatusBadge.Tone.INFO);refreshView();}
    private void resumeSimulation(){if(simulator==null)return;simulator.resume();record(focusedId(),"Simulation resumed","Movement resumed",StatusBadge.Tone.INFO);refreshView();}
    private void stopSimulation(boolean closeAfter){if(simulator==null||!simulator.isRunning()){if(closeAfter)dispose();return;}final BusFleetSimulator stopping=simulator;new SwingWorker<Void,Void>(){protected Void doInBackground(){stopping.stop();return null;}protected void done(){record("All","Simulation stopped","Fleet scheduler closed",StatusBadge.Tone.INFO);refreshView();if(closeAfter)dispose();}}.execute();}
    private void closeWindow(){if(closing)return;closing=true;if(refreshTimer!=null)refreshTimer.stop();if(simulator!=null&&simulator.isRunning())stopSimulation(true);else dispose();}
    private SimulatedBus selectedBus(){if(focusedBus==null&&simulator!=null&&!simulator.getBuses().isEmpty())focusedBus=simulator.getBuses().get(0);return focusedBus;}
    private String focusedId(){return focusedBus==null?"All":focusedBus.getId();}
    private void toggleDelay(){SimulatedBus bus=selectedBus();if(bus==null)return;boolean delayed=bus.telemetry().getStatus()!=BusState.EN_RETARD;bus.setDelayed(delayed);record(bus.getId(),delayed?"Delay simulated":"Delay cleared",delayed?"Existing simulator delay factor applied":"Normal speed restored",delayed?StatusBadge.Tone.DELAYED:StatusBadge.Tone.INFO);refreshView();}
    private void breakDown(){
        SimulatedBus bus=selectedBus();if(bus==null)return;
        JPanel body=new JPanel(new BorderLayout());body.setOpaque(false);
        javax.swing.JTextArea prompt=new javax.swing.JTextArea("Declare bus "+bus.getId()+" as broken down?\nTelemetry will report Breakdown until restarted.");
        prompt.setEditable(false);prompt.setFocusable(false);prompt.setOpaque(false);
        prompt.setLineWrap(true);prompt.setWrapStyleWord(true);prompt.setBorder(BorderFactory.createEmptyBorder());
        prompt.setForeground(CityMoveTokens.NAVY);prompt.setFont(CityMoveTokens.font(Font.PLAIN,13));
        body.add(prompt,BorderLayout.CENTER);
        JButton confirm=CityMoveButtons.danger("Confirm breakdown");
        boolean[] accepted=new boolean[1];
        CityMoveDialog dialog=new CityMoveDialog(this,"Confirm breakdown",body,confirm,()->{});
        confirm.addActionListener(e->{accepted[0]=true;dialog.dispose();});
        dialog.setVisible(true);
        if(!accepted[0])return;
        bus.breakDown();record(bus.getId(),"Breakdown","Bus stopped by operator",StatusBadge.Tone.BROKEN);refreshView();
    }
    private void restartBus(){SimulatedBus bus=selectedBus();if(bus==null)return;bus.restart();record(bus.getId(),"Service resumed","Bus restarted",StatusBadge.Tone.ACTIVE);refreshView();}
    private void setTelemetry(boolean enabled){SimulatedBus bus=selectedBus();if(bus==null)return;bus.setTelemetryEnabled(enabled);record(bus.getId(),enabled?"TCP telemetry resumed":"TCP telemetry suspended",enabled?"TCP sends resumed":"Movement continues without TCP sends",StatusBadge.Tone.OFFLINE);refreshView();}
    private void applySpeed(){SimulatedBus bus=selectedBus();if(bus==null)return;try{bus.setSpeedKmh(speedSlider.getValue());record(bus.getId(),"Speed changed",speedSlider.getValue()+" km/h",StatusBadge.Tone.ACTIVE);refreshView();}catch(IllegalArgumentException ex){showInline(ex.getMessage());}}
    private void onFleetTick(SimulatedBus bus,String message){
        boolean connected=simulator!=null&&simulator.isTcpConnected();
        if(message!=null&&message.startsWith("COURSE_")){
            String[] parts=message.split("\\|",3);
            String code=parts[0],tripId=parts.length>1?parts[1]:"",details=parts.length>2?parts[2]:"";
            String event="Scheduled course";StatusBadge.Tone tone=StatusBadge.Tone.INFO;
            if("COURSE_WAITING".equals(code)){event="Waiting for scheduled course";tone=StatusBadge.Tone.DELAYED;}
            else if("COURSE_REPOSITIONING".equals(code)){event="Non-commercial repositioning";}
            else if("COURSE_MISSED".equals(code)){event="Scheduled course missed";tone=StatusBadge.Tone.BROKEN;}
            else if("COURSE_STARTED".equals(code)){event="Scheduled course started";tone=StatusBadge.Tone.ACTIVE;}
            else if("COURSE_FINISHED".equals(code)){event="Scheduled course finished";tone=StatusBadge.Tone.ACTIVE;}
            else if("COURSE_ACKNOWLEDGED".equals(code)){event="Scheduled course acknowledged";}
            record(bus.getId(),event,tripId.isEmpty()?details:tripId+" · "+details,tone);
        }
        if(previousTcpConnected==null||previousTcpConnected.booleanValue()!=connected){
            record(bus.getId(),connected?(previousTcpConnected==null?"TCP connected":"TCP reconnected"):"TCP disconnected",
                    connected?"Telemetry acknowledged by server":"Telemetry send failed; retrying next tick",
                    connected?StatusBadge.Tone.ACTIVE:StatusBadge.Tone.BROKEN);
            setConnectionError(connected?null:"TCP unavailable · simulation controls remain usable");
            previousTcpConnected=connected;
        }
        String rejectionPrefix="Télémétrie refusée par le serveur · ";
        if(message!=null&&message.startsWith(rejectionPrefix)){
            String reason=message.substring(rejectionPrefix.length());
            if(!reason.equals(lastTelemetryRejection))record(bus.getId(),"Telemetry rejected",reason,StatusBadge.Tone.BROKEN);
            lastTelemetryRejection=reason;
            setConnectionError("Server rejected telemetry · "+reason);
        }else if(message!=null&&message.startsWith("ACK · ")){
            lastTelemetryRejection=null;
            setConnectionError(null);
        }
        refreshView();
    }
    private void refreshView(){
        boolean connected=simulator!=null&&simulator.isTcpConnected();
        tcpState.setText(connected?"Connected":"Disconnected");
        tcpState.setForeground(connected?CityMoveTokens.ACTIVE_TEXT:CityMoveTokens.BROKEN_TEXT);
        serverValue.setText(host.getText().trim()+":"+port.getValue());
        serverValue.setForeground(CityMoveTokens.NAVY);
        SimulatedBus bus=selectedBus();
        movementLineSlot.removeAll();
        if(bus==null){
            lastSyncedBusId=null;
            movementTitle.setText("BUS MOVEMENT");
            movementPosition.setText("—");movementSpeed.setText("—");movementNext.setText("—");movementProgress.setText("—");movementPhase.setText("—");
            segmentProgress.setValue(0);
            telemetryState.setText("Not transmitting");telemetryState.setForeground(CityMoveTokens.TEXT_SECONDARY);
        }else{
            BusTelemetry t=bus.telemetry();
            movementTitle.setText("BUS MOVEMENT · "+bus.getId());
            LineOption lineOpt=lineById.get(bus.getLineId());
            movementLineSlot.add(new LineChip(lineOpt==null?bus.getLineId():lineOpt.label,lineNumber(bus.getLineId())));
            movementPosition.setText(String.format(java.util.Locale.ROOT,"(%.1f, %.1f)",t.getX(),t.getY()));
            movementSpeed.setText(String.format(java.util.Locale.ROOT,"%.1f",t.getSpeedKmh()));
            movementNext.setText(stationNames.containsKey(t.getTargetStationId())?stationNames.get(t.getTargetStationId()):t.getTargetStationId());
            int progress=(int)Math.round(bus.getSegmentProgress()*100);
            movementProgress.setText(progress+"%");segmentProgress.setValue(progress);
            movementPhase.setText(formatMovementPhase(t,bus.scheduleState()));
            boolean running=simulator!=null&&simulator.isRunning();
            if(!running){telemetryState.setText("Not transmitting");telemetryState.setForeground(CityMoveTokens.TEXT_SECONDARY);}
            else{telemetryState.setText(bus.isTelemetryEnabled()?"Transmitting":"Suspended");telemetryState.setForeground(bus.isTelemetryEnabled()?CityMoveTokens.ACTIVE_TEXT:CityMoveTokens.DELAYED_TEXT);}
            if(!bus.getId().equals(lastSyncedBusId)&&!speedSlider.getValueIsAdjusting()){
                lastSyncedBusId=bus.getId();
                speedSlider.setValue((int)Math.round(bus.getSpeedKmh()));
                speedValueLabel.setText(speedSlider.getValue()+" km/h");
            }
        }
        movementLineSlot.revalidate();movementLineSlot.repaint();
        BusFleetSimulator.TelemetryMetrics metrics=simulator==null?null:simulator.getTelemetryMetrics();
        long lastSuccessfulSend=metrics==null?0L:metrics.getLastSuccessfulSendMillis();
        boolean sending=simulator!=null&&simulator.isRunning()&&simulator.isTcpConnected();
        lastSent.setText(formatLastSent(lastSuccessfulSend,sending));
        messageCount.setText(String.valueOf(metrics==null?0L:metrics.getSuccessfulMessageCount()));
        replaceHeader(false);updateControls();eventModel.fireTableDataChanged();
        repaint();
    }
    static String formatLastSent(long timestampMillis,boolean connectionActive){
        if(timestampMillis<=0L)return "Not sent";
        String time=new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new Date(timestampMillis));
        return connectionActive?time:time+" · last success";
    }
    private void record(String bus,String event,String details,StatusBadge.Tone tone){eventModel.add(new EventRow(new Date(),bus,event,details,tone));}
    private void setConnectionError(String message){connectionMessage.removeAll();boolean show=message!=null&&!message.trim().isEmpty();if(show)connectionMessage.add(new InlineMessage(InlineMessage.Kind.ERROR,message),BorderLayout.CENTER);connectionMessage.setVisible(show);connectionMessage.revalidate();connectionMessage.repaint();}
    private void showInline(String message){setConnectionError(message);}
    private void setBackendMessage(String message){setBackendMessage(message,false);}
    private void setBackendMessage(String message,boolean retry){backendMessage.removeAll();boolean show=message!=null&&!message.trim().isEmpty();if(show){backendMessage.add(new InlineMessage(retry?InlineMessage.Kind.ERROR:InlineMessage.Kind.INFO,message),BorderLayout.CENTER);if(retry)backendMessage.add(retryScheduleButton,BorderLayout.EAST);}backendMessage.setVisible(show);backendMessage.revalidate();backendMessage.repaint();}

    private void loadBackendLines(boolean force){
        long now=System.currentTimeMillis();if(backendLoadPending||!scheduleLoadState.begin(now,15000L,force))return;
        backendLoadPending=true;lastBackendLoadAttemptMillis=now;setPlanningStatus();
        new SwingWorker<LineSnapshot,Void>(){
        protected LineSnapshot doInBackground()throws Exception{
            ORB orb=ORB.init(new String[]{"-ORBInitialHost",AppConfig.corbaInitialHost(),"-ORBInitialPort",String.valueOf(AppConfig.corbaInitialPort())},null);
            try{
                NamingContextExt naming=NamingContextExtHelper.narrow(orb.resolve_initial_references("NameService"));
                PassengerService passenger=PassengerServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_PASSENGER_SERVICE));
                LineDTO[] fetched=passenger.getLines();List<LineOption> options=new ArrayList<LineOption>();
                Map<String,String> names=new LinkedHashMap<String,String>(),busStatuses=new LinkedHashMap<String,String>(),busLines=new LinkedHashMap<String,String>();
                Map<String,StationDTO> stationDtos=new LinkedHashMap<String,StationDTO>();Map<String,BusDTO> busDtos=new LinkedHashMap<String,BusDTO>();
                if(fetched!=null)for(LineDTO line:fetched)if(line!=null&&line.id!=null){
                    StationDTO[] stops=passenger.getStationsForLine(line.id);String[] ids=line.stationIds!=null&&line.stationIds.length>0?line.stationIds:(stops==null?new String[0]:stationIds(stops));
                    List<String> stopNames=new ArrayList<String>();if(stops!=null)for(StationDTO station:stops)if(station!=null){stationDtos.put(station.id,station);names.put(station.id,station.name==null?station.id:station.name);stopNames.add(station.name==null?station.id:station.name);}
                    options.add(new LineOption(line.id,line.name==null?line.id:line.name,ids,stopNames,stationDtos,line.colorHex));
                    BusDTO[] buses=passenger.getBusesForLine(line.id);if(buses!=null)for(BusDTO bus:buses)if(bus!=null&&bus.id!=null){busDtos.put(bus.id,bus);busStatuses.put(bus.id,busStatus(bus.status));busLines.put(bus.id,line.id);}
                }
                List<BusRoute> profiles=new ArrayList<BusRoute>();BusRoute[] seeded=BusRoute.seededRoutes();
                for(BusDTO dto:busDtos.values()){LineOption line=null;for(LineOption option:options)if(option.id.equals(busLines.get(dto.id))){line=option;break;}if(line==null||line.stationIds.length<2)continue;BusRoute profile=null;for(BusRoute route:seeded)if(route.id.equals(dto.id)){profile=route;break;}if(profile==null)profile=new BusRoute(dto.id,dto.plateNumber,dto.lineId,0,line.stationIds,new double[line.stationIds.length][2],0);profiles.add(line.routeFor(profile));}
                Map<String,List<ScheduledTripPlan>> plans=new LinkedHashMap<String,List<ScheduledTripPlan>>();boolean scheduleAvailable=false;
                try{AdminService admin=AdminServiceHelper.narrow(naming.resolve_str(AppConfig.CORBA_ADMIN_SERVICE));ScheduledTripDTO[] trips=admin.listScheduledTrips();scheduleAvailable=true;
                    if(trips!=null)for(ScheduledTripDTO dto:trips){if(dto==null||dto.busId==null||dto.busId.trim().isEmpty())continue;ScheduledTripPlan plan=ScheduledTripPlan.fromDto(dto);BusRoute assigned=null;for(BusRoute profile:profiles)if(profile.id.equals(plan.busId)){assigned=profile;break;}if(assigned!=null){plan.validateAgainst(assigned);List<ScheduledTripPlan> assignedPlans=plans.get(plan.busId);if(assignedPlans==null){assignedPlans=new ArrayList<ScheduledTripPlan>();plans.put(plan.busId,assignedPlans);}assignedPlans.add(plan);}}
                }catch(org.omg.CORBA.BAD_OPERATION oldAdmin){scheduleAvailable=false;}
                return new LineSnapshot(options,names,busStatuses,busLines,profiles,plans,scheduleAvailable);
            }finally{orb.destroy();}
        }
        protected void done(){backendLoadPending=false;if(closing)return;try{LineSnapshot snapshot=get();if(!snapshot.options.isEmpty()){corbaAvailable=true;lines.clear();lineById.clear();for(LineOption line:snapshot.options)addLine(line);stationNames.clear();stationNames.putAll(snapshot.stationNames);backendBusStatus.clear();backendBusStatus.putAll(snapshot.busStatuses);backendBusLine.clear();backendBusLine.putAll(snapshot.busLines);selectionModel.setBackendFleet(snapshot.busProfiles);selectionModel.updateLineOptions();
                if(snapshot.scheduleAvailable){scheduledTripsByBus.clear();scheduledTripsByBus.putAll(snapshot.plans);scheduleLoadState.loaded(countPlans(snapshot.plans),System.currentTimeMillis());}
                else{scheduledTripsByBus.clear();scheduleLoadState.unavailable("AdminService.listScheduledTrips() indisponible ou non compatible.");}
            }else{corbaAvailable=false;if(snapshot.scheduleAvailable){scheduledTripsByBus.clear();scheduledTripsByBus.putAll(snapshot.plans);scheduleLoadState.loaded(countPlans(snapshot.plans),System.currentTimeMillis());}
                else scheduleLoadState.unavailable("Aucune ligne Admin disponible et courses non consultables.");}setPlanningStatus();refreshView();}
            catch(Exception unavailable){corbaAvailable=false;scheduledTripsByBus.clear();Throwable cause=unavailable.getCause()==null?unavailable:unavailable.getCause();scheduleLoadState.unavailable(cause.getMessage());setPlanningStatus();refreshView();}}
    }.execute();}
    private static int countPlans(Map<String,List<ScheduledTripPlan>> plans){int count=0;if(plans!=null)for(List<ScheduledTripPlan> assigned:plans.values())if(assigned!=null)count+=assigned.size();return count;}
    private void setPlanningStatus(){
        ScheduleLoadState.Status status=scheduleLoadState.status();String message;
        if(status==ScheduleLoadState.Status.LOADING)message="Planning Admin : chargement en cours…";
        else if(status==ScheduleLoadState.Status.UNAVAILABLE)message="Planning indisponible : "+scheduleLoadState.reason()+" Réessai automatique et bouton manuel disponibles.";
        else if(status==ScheduleLoadState.Status.EMPTY)message="Serveur Admin accessible, mais planning vide. La simulation planifiée est bloquée.";
        else{String time=new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.ROOT).format(new Date(scheduleLoadState.loadedAtMillis()));message="Planning chargé : "+scheduleLoadState.tripCount()+" course(s) · "+time+". Vérification à nouveau avant Start.";}
        setBackendMessage(message,status==ScheduleLoadState.Status.UNAVAILABLE);
    }
    private static String[] stationIds(StationDTO[] stations){String[] result=new String[stations.length];for(int i=0;i<stations.length;i++)result[i]=stations[i].id;return result;}
    private void addLine(LineOption line){lines.add(line);lineById.put(line.id,line);}
    private void fillBusFocus(){busFocus.removeAllItems();if(simulator!=null)for(SimulatedBus bus:simulator.getBuses())busFocus.addItem(new BusChoice(bus));if(focusedBus!=null)for(int i=0;i<busFocus.getItemCount();i++)if(busFocus.getItemAt(i).bus==focusedBus)busFocus.setSelectedIndex(i);}
    private boolean simulatorRunning(){return simulator!=null&&simulator.isRunning();}

    private static final class OverviewContainer extends JPanel implements Scrollable {
        OverviewContainer(){super(new GridBagLayout());setOpaque(false);}
        @Override public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        @Override public int getScrollableUnitIncrement(Rectangle visibleRect,int orientation,int direction){return 16;}
        @Override public int getScrollableBlockIncrement(Rectangle visibleRect,int orientation,int direction){return 48;}
        @Override public boolean getScrollableTracksViewportWidth(){return true;}
        @Override public boolean getScrollableTracksViewportHeight(){
            if(getParent()==null)return true;
            return getParent().getHeight()>=getPreferredSize().height;
        }
    }

    private static final class ResponsiveHeader extends JPanel {
        private final Component left;
        private final Component right;
        ResponsiveHeader(Component left,Component right){
            super(null);this.left=left;this.right=right;setOpaque(false);
            add(left);add(right);
        }
        @Override public Dimension getPreferredSize(){
            Dimension ld=left.getPreferredSize(), rd=right.getPreferredSize();
            int avail=getWidth();
            if(avail<=0||avail>=ld.width+8+rd.width)return new Dimension(ld.width+8+rd.width,Math.max(ld.height,rd.height));
            return new Dimension(Math.max(ld.width,rd.width),ld.height+4+rd.height);
        }
        @Override public Dimension getMinimumSize(){
            Dimension ld=left.getPreferredSize(), rd=right.getPreferredSize();
            return new Dimension(Math.max(ld.width,rd.width),ld.height+4+rd.height);
        }
        @Override public void doLayout(){
            int w=getWidth();
            Dimension ld=left.getPreferredSize(), rd=right.getPreferredSize();
            if(w>=ld.width+8+rd.width){
                int h=Math.max(ld.height,rd.height);
                left.setBounds(0,(h-ld.height)/2,ld.width,ld.height);
                right.setBounds(Math.max(ld.width+8,w-rd.width),(h-rd.height)/2,rd.width,rd.height);
            }else{
                left.setBounds(0,0,Math.min(w,ld.width),ld.height);
                right.setBounds(0,ld.height+4,Math.min(w,rd.width),rd.height);
            }
        }
    }

    private static String formatMovementPhase(BusTelemetry telemetry,String scheduleState){
        String mode=telemetry==null?null:telemetry.getMotionMode();
        if(mode!=null&&!mode.trim().isEmpty())return mode;
        if(scheduleState!=null){
            String lower=scheduleState.toLowerCase(java.util.Locale.ROOT);
            if(lower.contains("waiting"))return "WAITING";
            if(lower.contains("complete"))return "COMPLETE";
        }
        return "UNSCHEDULED";
    }

    private final class SelectionCheckRenderer implements TableCellRenderer {
        private final CityMoveCheckBox box=new CityMoveCheckBox("");
        private final JPanel host=new JPanel(new GridBagLayout());
        SelectionCheckRenderer(){host.setOpaque(true);box.setHorizontalAlignment(SwingConstants.CENTER);host.add(box);}
        @Override public Component getTableCellRendererComponent(JTable t,Object v,boolean s,boolean f,int r,int c){
            host.setBackground(s?CityMoveTokens.ACCENT_TINT:t.getBackground());
            box.setSelected(Boolean.TRUE.equals(v));
            box.setEnabled(!simulatorRunning()&&r<BusFleetSimulator.MAX_SIMULATED_BUSES);
            return host;
        }
    }

    private final class BusSelectionIdRenderer extends DefaultTableCellRenderer {
        @Override public Component getTableCellRendererComponent(JTable t,Object v,boolean s,boolean f,int r,int c){
            Component comp=super.getTableCellRendererComponent(t,v,s,f,r,c);
            setHorizontalAlignment(LEFT);
            setFont(CityMoveTokens.font(Font.BOLD,13));
            int modelRow=t.convertRowIndexToModel(r);
            boolean checked=selectionModel.selected(modelRow);
            if(!s)setForeground(checked?CityMoveTokens.NAVY:CityMoveTokens.TEXT_SECONDARY);
            return comp;
        }
    }

    private final class EventCellRenderer implements TableCellRenderer {
        private final JPanel host=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));
        private final EventDot dot=new EventDot();
        private final JLabel text=new JLabel();
        EventCellRenderer(){
            host.setOpaque(true);
            host.setLayout(new GridBagLayout());
            JPanel inner=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));inner.setOpaque(false);
            text.setFont(CityMoveTokens.font(Font.BOLD,13));
            inner.add(dot);inner.add(text);
            GridBagConstraints gbc=new GridBagConstraints();gbc.anchor=GridBagConstraints.WEST;gbc.weightx=1;gbc.insets=new Insets(0,4,0,4);
            host.add(inner,gbc);
        }
        @Override public Component getTableCellRendererComponent(JTable t,Object v,boolean s,boolean f,int r,int c){
            host.setBackground(s?CityMoveTokens.ACCENT_TINT:t.getBackground());
            int modelRow=t.convertRowIndexToModel(r);
            StatusBadge.Tone tone=eventModel.toneAt(modelRow);
            dot.setColor(dotColor(tone));
            text.setForeground(inkColor(tone));
            text.setText(v==null?"—":String.valueOf(v));
            return host;
        }
        private Color dotColor(StatusBadge.Tone tone){
            switch(tone){case ACTIVE:return CityMoveTokens.ACTIVE;case DELAYED:return CityMoveTokens.DELAYED;case BROKEN:return CityMoveTokens.BROKEN;case OFFLINE:return CityMoveTokens.OFFLINE;default:return CityMoveTokens.ACCENT_BRIGHT;}
        }
        private Color inkColor(StatusBadge.Tone tone){
            switch(tone){case ACTIVE:return CityMoveTokens.ACTIVE_TEXT;case DELAYED:return CityMoveTokens.DELAYED_TEXT;case BROKEN:return CityMoveTokens.BROKEN_TEXT;case OFFLINE:return CityMoveTokens.OFFLINE_TEXT;default:return CityMoveTokens.ACCENT_TEXT;}
        }
    }

    private static final class EventDot extends javax.swing.JComponent {
        private Color color=CityMoveTokens.ACCENT_BRIGHT;
        EventDot(){setPreferredSize(new Dimension(8,8));setMinimumSize(new Dimension(8,8));setOpaque(false);}
        void setColor(Color c){color=c;}
        @Override protected void paintComponent(Graphics graphics){Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(color);g.fillOval(0,0,8,8);g.dispose();}
    }

    private final class BusSelectionModel extends AbstractTableModel{
        private final List<BusRoute> base=new ArrayList<BusRoute>();private final List<String> ids=new ArrayList<String>();private final List<Boolean> selected=new ArrayList<Boolean>();private final List<LineOption> routes=new ArrayList<LineOption>();private List<SimulatedBus> active=Collections.emptyList();
        BusSelectionModel(){for(BusRoute route:BusRoute.seededRoutes())addProfile(route,true);}
        private void addProfile(BusRoute route,boolean enabled){base.add(route);ids.add(route.id);selected.add(enabled);String[] stationIds=route.stationIds.clone();List<String> names=new ArrayList<String>();for(String id:stationIds)names.add(id);routes.add(new LineOption(route.lineId,route.lineId,stationIds,names,null,route.lineId));}
        public int getRowCount(){return ids.size();}public int getColumnCount(){return 4;}public String getColumnName(int c){return new String[]{"","BUS ID","ASSIGNED ROUTE","STATUS"}[c];}public Class<?> getColumnClass(int c){return c==0?Boolean.class:Object.class;}public boolean isCellEditable(int r,int c){return c==0&&!isRunning()&&r<BusFleetSimulator.MAX_SIMULATED_BUSES||c==2&&!isRunning()&&corbaAvailable&&!scheduledTripsByBus.containsKey(ids.get(r));}
        public Object getValueAt(int r,int c){SimulatedBus bus=busFor(ids.get(r));switch(c){case 0:return selected.get(r);case 1:return ids.get(r);case 2:return routes.get(r);default:return bus==null?backendBusStatus.containsKey(ids.get(r))?backendBusStatus.get(ids.get(r)):"—":stateName(bus.telemetry().getStatus());}}
        public void setValueAt(Object value,int r,int c){if(c==0){boolean next=Boolean.TRUE.equals(value);if(next&&selectedCount()>=BusFleetSimulator.MAX_SIMULATED_BUSES)return;if(!next&&selectedCount()<=1)return;selected.set(r,next);fireTableRowsUpdated(r,r);updateControls();}else if(c==2&&value instanceof LineOption){setRoute(r,(LineOption)value);}}
        boolean selected(int r){return selected.get(r);}int selectedCount(){int n=0;for(Boolean value:selected)if(Boolean.TRUE.equals(value))n++;return n;}String busId(int r){return ids.get(r);}BusRoute route(int r){return routes.get(r).routeFor(base.get(r));}SimulatedBus busAt(int r){return busFor(ids.get(r));}void setRoute(int r,LineOption line){if(!routes.get(r).id.equals(line.id))record(ids.get(r),"Route changed",line.label,StatusBadge.Tone.INFO);routes.set(r,line);if(focusedBus!=null&&focusedBus.getId().equals(ids.get(r))&&!isRunning())focusedBus=new SimulatedBus(route(r),focusedBus.getSpeedKmh());fireTableRowsUpdated(r,r);refreshView();}
        void setBackendFleet(List<BusRoute> fleet){base.clear();ids.clear();selected.clear();routes.clear();int row=0;for(BusRoute route:fleet)addProfile(route,row++<BusFleetSimulator.MAX_SIMULATED_BUSES);fireTableDataChanged();updateControls();}
        void updateLineOptions(){for(int i=0;i<routes.size();i++){LineOption current=lineById.get(backendBusLine.containsKey(ids.get(i))?backendBusLine.get(ids.get(i)):routes.get(i).id);if(current!=null)routes.set(i,current);else if(!lines.isEmpty())routes.set(i,lines.get(0));}if(table.getColumnModel().getColumnCount()>2)table.getColumnModel().getColumn(2).setCellEditor(new LineEditor());fireTableDataChanged();}
        void setActiveBuses(List<SimulatedBus> buses){active=buses;fireTableDataChanged();}
        private SimulatedBus busFor(String id){for(SimulatedBus bus:active)if(bus.getId().equals(id))return bus;return null;}private boolean isRunning(){return simulator!=null&&simulator.isRunning();}
    }
    private final class LineEditor extends javax.swing.AbstractCellEditor implements TableCellEditor{
        private final JComboBox<LineOption> combo=new JComboBox<LineOption>();LineEditor(){for(LineOption line:lines)combo.addItem(line);combo.addActionListener(e->stopCellEditing());}
        public Object getCellEditorValue(){return combo.getSelectedItem();}public Component getTableCellEditorComponent(JTable t,Object value,boolean selected,int row,int col){combo.removeAllItems();for(LineOption line:lines)combo.addItem(line);combo.setSelectedItem(value);return combo;}
    }
    private final class RouteStrip extends JPanel{
        RouteStrip(){setOpaque(true);setBackground(CityMoveTokens.SUBTLE);setBorder(BorderFactory.createEmptyBorder(8,8,8,8));}
        protected void paintComponent(Graphics graphics){
            super.paintComponent(graphics);Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            SimulatedBus bus=selectedBus();if(bus==null){g.setFont(CityMoveTokens.font(Font.PLAIN,13));g.setColor(CityMoveTokens.TEXT_SECONDARY);String empty="Select a bus to see its route.";FontMetrics fm=g.getFontMetrics();g.drawString(empty,(getWidth()-fm.stringWidth(empty))/2,(getHeight()+fm.getAscent()-fm.getDescent())/2);g.dispose();return;}
            String[] ids=bus.getRouteStationIds();Color routeColor=lineColor(bus.getLineId());int left=28,right=Math.max(left+1,getWidth()-28),y=38;
            g.setColor(routeColor);g.fillRoundRect(left,y-3,right-left,6,6,6);
            String targetId=bus.telemetry().getTargetStationId();
            for(int i=0;i<ids.length;i++){
                int x=left+(right-left)*i/Math.max(1,ids.length-1);
                g.setColor(Color.WHITE);g.fillOval(x-6,y-6,12,12);
                g.setColor(CityMoveTokens.NAVY);g.setStroke(new BasicStroke(2.5f));g.drawOval(x-6,y-6,12,12);
                String label=stationNames.containsKey(ids[i])?stationNames.get(ids[i]):ids[i];
                g.setFont(CityMoveTokens.font(Font.BOLD,11));
                g.setColor(ids[i].equals(targetId)?CityMoveTokens.ACCENT:CityMoveTokens.TEXT_BODY_2);
                FontMetrics lfm=g.getFontMetrics();
                int maxW=Math.max(40,(right-left)/Math.max(1,ids.length)-6);
                while(lfm.stringWidth(label)>maxW&&label.length()>3)label=label.substring(0,label.length()-2)+"…";
                int lx=Math.max(4,Math.min(getWidth()-lfm.stringWidth(label)-4,x-lfm.stringWidth(label)/2));
                g.drawString(label,lx,y+24);
            }
            int seg=Math.max(0,bus.getSegmentIndex());
            double prog=Math.max(0.0,Math.min(1.0,bus.getSegmentProgress()));
            double ratio;
            if(seg>=ids.length-1){
                ratio=prog<=0.0?1.0:(1.0-prog);
            }else{
                ratio=(seg+prog)/Math.max(1,ids.length-1);
            }
            ratio=Math.max(0.0,Math.min(1.0,ratio));
            double px=left+(right-left)*ratio;
            g.setFont(CityMoveTokens.font(Font.BOLD,11));
            String busText=bus.getId().replace("BUS-","B-");
            FontMetrics bfm=g.getFontMetrics();
            int pillW=Math.max(44,bfm.stringWidth(busText)+16);
            int halfW=pillW/2;
            int bx=(int)Math.round(Math.min(right-halfW,Math.max(left+halfW,px)));
            Color busFill=statusFill(bus.telemetry().getStatus());
            g.setColor(busFill);g.fillRoundRect(bx-halfW,4,pillW,22,12,12);
            g.setColor(Color.WHITE);g.setStroke(new BasicStroke(2.0f));g.drawRoundRect(bx-halfW,4,pillW,22,12,12);
            g.drawString(busText,bx-bfm.stringWidth(busText)/2,4+(22+bfm.getAscent()-bfm.getDescent())/2);
            g.dispose();
        }
        private Color statusFill(BusState status){switch(status){case EN_SERVICE:return CityMoveTokens.ACTIVE;case EN_RETARD:return CityMoveTokens.DELAYED;case EN_PANNE:return CityMoveTokens.BROKEN;default:return CityMoveTokens.OFFLINE;}}
    }
    private static final class BusChoice{final SimulatedBus bus;BusChoice(SimulatedBus b){bus=b;}public String toString(){return bus.getId();}}
    private static final class LineOption{final String id,label;final String[] stationIds;final List<String> names;final Map<String,StationDTO> stations;final String color;LineOption(String id,String label,String[] ids,List<String> names,Map<String,StationDTO> stations,String color){this.id=id;this.label=label;this.stationIds=ids==null?new String[0]:ids.clone();this.names=new ArrayList<String>(names);this.stations=stations==null?Collections.<String,StationDTO>emptyMap():new LinkedHashMap<String,StationDTO>(stations);this.color=color;}int number(){try{return Integer.parseInt(id.replaceAll("[^0-9]",""));}catch(Exception ex){return 0;}}BusRoute routeFor(BusRoute base){if(stations.isEmpty()||stationIds.length<2)return base;try{return BusRoute.withLine(base,id,stationIds,stations);}catch(IllegalArgumentException ex){return base;}}public String toString(){return label;}}
    private static final class LineSnapshot{final List<LineOption> options;final Map<String,String> stationNames,busStatuses,busLines;final List<BusRoute> busProfiles;final Map<String,List<ScheduledTripPlan>> plans;final boolean scheduleAvailable;LineSnapshot(List<LineOption> o,Map<String,String> n,Map<String,String> s,Map<String,String> b,List<BusRoute> profiles,Map<String,List<ScheduledTripPlan>> trips,boolean available){options=o;stationNames=n;busStatuses=s;busLines=b;busProfiles=profiles;plans=trips;scheduleAvailable=available;}}
    private static final class EventRow{final Date time;final String bus,event,details;final StatusBadge.Tone tone;EventRow(Date t,String b,String e,String d,StatusBadge.Tone tone){time=t;bus=b;event=e;details=d;this.tone=tone;}}
    private static final class EventModel extends AbstractTableModel{
        private final String[] columns={"TIME","BUS","EVENT","DETAILS"};
        private final List<EventRow> rows=new ArrayList<EventRow>();
        public int getRowCount(){return rows.size();}public int getColumnCount(){return 4;}public String getColumnName(int c){return columns[c];}
        public Object getValueAt(int r,int c){EventRow x=rows.get(r);switch(c){case 0:return new java.text.SimpleDateFormat("HH:mm:ss").format(x.time);case 1:return x.bus;case 2:return x.event;default:return x.details;}}
        StatusBadge.Tone toneAt(int r){return rows.get(r).tone;}
        void add(EventRow row){rows.add(0,row);while(rows.size()>MAX_EVENTS)rows.remove(rows.size()-1);fireTableDataChanged();}
    }
    private static int lineNumber(String id){if(id==null)return 0;try{return Integer.parseInt(id.replaceAll("[^0-9]",""));}catch(Exception ex){return 0;}}
    private static String stateName(BusState s){switch(s){case EN_SERVICE:return"Active";case EN_RETARD:return"Delayed";case EN_PANNE:return"Broken down";case HORS_LIGNE:return"Offline";default:return"—";}}
    private static String busStatus(com.citymove.corba.BusStatus s){if(s==null)return"—";switch(s.value()){case com.citymove.corba.BusStatus._EN_SERVICE:return"Active";case com.citymove.corba.BusStatus._EN_RETARD:return"Delayed";case com.citymove.corba.BusStatus._EN_PANNE:return"Broken down";case com.citymove.corba.BusStatus._HORS_LIGNE:return"Offline";default:return"—";}}
    private static Color lineColor(String id){if(id!=null&&id.endsWith("1"))return CityMoveTokens.LINE_1;if(id!=null&&id.endsWith("2"))return CityMoveTokens.LINE_2;if(id!=null&&id.endsWith("3"))return CityMoveTokens.LINE_3;return CityMoveTokens.ACCENT;}
    private static StatusBadge.Tone toneForState(String text){if("Active".equals(text))return StatusBadge.Tone.ACTIVE;if("Delayed".equals(text))return StatusBadge.Tone.DELAYED;if("Broken down".equals(text))return StatusBadge.Tone.BROKEN;return StatusBadge.Tone.OFFLINE;}
}
