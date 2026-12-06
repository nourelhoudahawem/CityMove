package com.citymove.clients.passenger;

import com.citymove.clients.common.CorbaSession;
import com.citymove.clients.common.NetworkMapPanel;
import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.common.config.AppConfig;
import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.EtaDTO;
import com.citymove.corba.ScheduledArrivalDTO;
import com.citymove.corba.LineDTO;
import com.citymove.corba.PassengerService;
import com.citymove.corba.StationDTO;
import com.citymove.ui.component.Card;
import com.citymove.ui.component.ConnectionBadge;
import com.citymove.ui.component.EmptyState;
import com.citymove.ui.component.InlineMessage;
import com.citymove.ui.component.LineChip;
import com.citymove.ui.component.StatusBadge;
import com.citymove.ui.component.WrapLayout;
import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.theme.CityMoveTokens;
import org.omg.CORBA.SystemException;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JToggleButton;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.Properties;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.ConcurrentHashMap;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** Public passenger information application; all live data comes from existing CORBA/JMS contracts. */
public final class PassengerDashboardFrame extends javax.swing.JFrame {
    private static final String HOME="home", LINES="lines", STATIONS="stations", PLANNING="planning", MAP="map";
    private static final ZoneId DISPLAY_ZONE=ZoneId.of("Africa/Tunis");
    private final CardLayout pageLayout=new CardLayout();
    private final JPanel pages=new JPanel(pageLayout);
    private final JPanel content=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));
    private final JPanel bannerHost=new JPanel(new BorderLayout());
    private final JPanel lineSelectorHome=new JPanel(new WrapLayout(FlowLayout.LEFT,CityMoveTokens.SPACE_8,6));
    private final JPanel lineSelectorMap=new JPanel(new WrapLayout(FlowLayout.LEFT,CityMoveTokens.SPACE_8,6));
    private final JPanel lineSelectorLines=new JPanel(new WrapLayout(FlowLayout.LEFT,CityMoveTokens.SPACE_8,6));
    private final JPanel lineSelectorStations=new JPanel(new WrapLayout(FlowLayout.LEFT,CityMoveTokens.SPACE_8,6));
    private final JPanel lineSelectorPlanning=new JPanel(new WrapLayout(FlowLayout.LEFT,CityMoveTokens.SPACE_8,6));
    private final JPanel homeMetrics=new JPanel(new GridLayout(1,4,CityMoveTokens.SPACE_12,0));
    private final JComboBox<StationOption> stationPicker=new JComboBox<StationOption>();
    private final JLabel scheduleTitle=new JLabel("PLANNED ARRIVALS — UNAVAILABLE");
    private final JLabel realtimeTitle=new JLabel("LIVE BUS ARRIVALS");
    private final JPanel scheduledDepartures=new JPanel();
    private final JPanel realtimeArrivals=new JPanel();
    private final DemoSchedule demoSchedule=DemoSchedule.load();
    private final JPanel homeDetails=new JPanel(new BorderLayout());
    private final JPanel linesContent=new JPanel();
    private final JPanel stationsContent=new JPanel();
    private final JPanel planningContent=new JPanel();
    private final JPanel alertsContent=new JPanel();
    private final JPanel homeMapStage=new JPanel(new CardLayout());
    private final NetworkMapPanel homeMap=new NetworkMapPanel(false,true);
    private final NetworkMapPanel fullMap=new NetworkMapPanel(false,true);
    private final JPanel mapHolder=new JPanel(new BorderLayout());
    private final JPanel navHost=new JPanel(new FlowLayout(FlowLayout.LEFT,0,0));
    private final JLabel connectionText=new JLabel();
    private final JLabel liveStatus=new JLabel("Loading network information...");
    private final JPanel header;
    private final JPanel headerRight=new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0));
    private final String corbaHost;
    private final int corbaPort;
    private final ConnectionLoader connectionLoader;
    private final Map<String,LineDTO> lineById=new LinkedHashMap<String,LineDTO>();
    private final Map<String,StationDTO> stationById=new LinkedHashMap<String,StationDTO>();
    private final Map<String,BusDTO> busById=new LinkedHashMap<String,BusDTO>();
    private final Map<String,List<EtaDTO>> etaByStation=new LinkedHashMap<String,List<EtaDTO>>();
    private final Map<String,List<ScheduledArrivalDTO>> scheduledByStation=new LinkedHashMap<String,List<ScheduledArrivalDTO>>();
    private final Set<String> etaUnavailableStations=Collections.newSetFromMap(new ConcurrentHashMap<String,Boolean>());
    private final List<AlertMessage> publicAlerts=new ArrayList<AlertMessage>();
    private final AtomicBoolean busRefreshInFlight=new AtomicBoolean();
    private final AtomicBoolean etaRefreshInFlight=new AtomicBoolean();
    private final AtomicBoolean connectionAttemptInFlight=new AtomicBoolean();
    private CorbaSession session;
    private PassengerService service;
    private volatile Boolean scheduledArrivalsSupported;
    private volatile JmsAlertConsumer consumer;
    private volatile boolean jmsConnected;
    private Thread alertThread;
    private volatile boolean closing;
    private Timer liveTimer;
    private String currentPage=HOME;
    private String selectedLineId;
    private String selectedStationId;
    private long lastEtaRefresh;
    private boolean dataLoaded;
    private boolean loadingNetwork;
    private boolean connectionFailed;
    private SwingWorker<NetworkSnapshot,Void> connectionWorker;
    private InlineMessage errorBanner;

    public PassengerDashboardFrame(){this(AppConfig.corbaInitialHost(),AppConfig.corbaInitialPort(),null);}

    PassengerDashboardFrame(String corbaHost,int corbaPort){this(corbaHost,corbaPort,null);}

    PassengerDashboardFrame(String corbaHost,int corbaPort,ConnectionLoader connectionLoader){
        super("CityMove | Passenger");
        this.corbaHost=corbaHost;this.corbaPort=corbaPort;
        this.connectionLoader=connectionLoader;
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1000,640));setSize(1440,900);setLocationRelativeTo(null);
        header=buildHeader();
        content.setBackground(CityMoveTokens.PAGE);content.setBorder(BorderFactory.createEmptyBorder(20,24,24,24));
        bannerHost.setOpaque(false);content.add(bannerHost,BorderLayout.NORTH);
        lineSelectorHome.setOpaque(false);lineSelectorMap.setOpaque(false);lineSelectorLines.setOpaque(false);lineSelectorStations.setOpaque(false);lineSelectorPlanning.setOpaque(false);pages.setOpaque(false);
        buildPages();
        refreshAllPages();
        JPanel root=new JPanel(new BorderLayout());root.setBackground(CityMoveTokens.PAGE);root.add(header,BorderLayout.NORTH);root.add(content,BorderLayout.CENTER);
        content.add(pages,BorderLayout.CENTER);setContentPane(root);
        homeMap.setOnStationSelected(s->{if(s!=null){selectedStationId=s.id;fullMap.selectStation(s.id,false);refreshHome();}});
        fullMap.setOnStationSelected(s->{if(s!=null){selectedStationId=s.id;homeMap.selectStation(s.id,false);refreshHome();}});
        addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent e){closeResources();}});
        setConnection(ConnectionBadge.State.RECONNECTING,"Connecting...");
        startAlertConsumer();
    }

    private JPanel buildHeader(){
        JPanel bar=new JPanel(new BorderLayout(12,0));bar.setBackground(CityMoveTokens.SURFACE);
        bar.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,CityMoveTokens.BORDER),BorderFactory.createEmptyBorder(0,24,0,24)));
        bar.setPreferredSize(new Dimension(0,CityMoveTokens.HEADER_HEIGHT));
        JPanel brand=new JPanel(new FlowLayout(FlowLayout.LEFT,10,0));brand.setOpaque(false);brand.setPreferredSize(new Dimension(232,CityMoveTokens.HEADER_HEIGHT));
        JLabel logo=new JLabel();logo.setIcon(CityMoveIcons.icon(CityMoveIcons.Name.BUS,22,CityMoveTokens.NAVY));logo.setHorizontalAlignment(JLabel.CENTER);logo.setOpaque(true);logo.setBackground(CityMoveTokens.ACCENT_BRIGHT);logo.setPreferredSize(new Dimension(32,32));logo.setBorder(BorderFactory.createEmptyBorder(5,5,5,5));
        JLabel name=new JLabel("CityMove");name.setForeground(CityMoveTokens.NAVY);name.setFont(CityMoveTokens.font(Font.BOLD,CityMoveTokens.FONT_BRAND));brand.add(logo);brand.add(name);bar.add(brand,BorderLayout.WEST);
        navHost.setOpaque(false);bar.add(navHost,BorderLayout.CENTER);
        headerRight.setOpaque(false);headerRight.add(connectionText);bar.add(headerRight,BorderLayout.EAST);rebuildNavigation();return bar;
    }
    private void rebuildNavigation(){
        navHost.removeAll();String[][] items={{HOME,"Home"},{LINES,"Bus Lines"},{STATIONS,"Stations"},{PLANNING,"Planning"},{MAP,"Network Map"}};
        for(String[] item:items){boolean active=item[0].equals(currentPage);JToggleButton tab=new JToggleButton(item[1]);tab.setFont(CityMoveTokens.font(active?Font.BOLD:Font.PLAIN,CityMoveTokens.FONT_PASSENGER_TAB));tab.setForeground(active?CityMoveTokens.ACCENT_TEXT:CityMoveTokens.TEXT_BODY_2);tab.setSelected(active);tab.setOpaque(false);tab.setContentAreaFilled(false);tab.setFocusPainted(true);tab.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,active?3:0,0,CityMoveTokens.ACCENT_BRIGHT),BorderFactory.createEmptyBorder(0,18,0,18)));tab.setPreferredSize(new Dimension(tab.getPreferredSize().width,CityMoveTokens.HEADER_HEIGHT));tab.setActionCommand(item[0]);tab.getAccessibleContext().setAccessibleName(item[1]);tab.addActionListener(e->showPage(e.getActionCommand()));navHost.add(tab);}
    }
    private void showPage(String page){currentPage=page;pageLayout.show(pages,page);rebuildNavigation();if(STATIONS.equals(page))ensureEtasFor(new ArrayList<String>(stationById.keySet()));if(PLANNING.equals(page))refreshPlanningPage();}
    public String getCurrentPageId(){return currentPage;}
    String getLiveStatusForTesting(){return liveStatus.getText();}
    boolean hasErrorBannerForTesting(){return errorBanner!=null;}
    int getStationCountForTesting(){return stationById.size();}
    String getFirstStationNameForTesting(){return stationById.isEmpty()?null:stationById.values().iterator().next().name;}
    void closeForTesting(){closeResources();}

    private void buildPages(){
        pages.add(buildHomePage(),HOME);pages.add(buildLinesPage(),LINES);pages.add(buildStationsPage(),STATIONS);pages.add(buildPlanningPage(),PLANNING);pages.add(buildMapPage(),MAP);
    }
    private JPanel buildHomePage(){
        JPanel page=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));page.setOpaque(false);JPanel overviewHeader=new JPanel(new BorderLayout(0,10));overviewHeader.setOpaque(false);overviewHeader.add(lineSelectorHome,BorderLayout.NORTH);homeMetrics.setOpaque(false);overviewHeader.add(homeMetrics,BorderLayout.CENTER);page.add(overviewHeader,BorderLayout.NORTH);
        JPanel columns=new JPanel(new GridBagLayout());columns.setOpaque(false);GridBagConstraints c=new GridBagConstraints();c.fill=GridBagConstraints.BOTH;c.gridy=0;c.weighty=1;c.gridx=0;c.weightx=1;c.insets=new Insets(0,0,0,16);
        JPanel left=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));left.setOpaque(false);Card mapCard=card("NETWORK MAP",null);homeMap.setPreferredSize(new Dimension(520,320));homeMapStage.setOpaque(false);homeMapStage.add(homeMap,"map");homeMapStage.add(new EmptyState("Network information is unavailable.",null),"empty");mapCard.add(homeMapStage,BorderLayout.CENTER);left.add(mapCard,BorderLayout.CENTER);Card alertCard=card("PUBLIC ALERTS",null);JScrollPane alertScroll=new JScrollPane(alertsContent);styleScroll(alertScroll);alertScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);alertCard.add(alertScroll,BorderLayout.CENTER);alertCard.setPreferredSize(new Dimension(0,150));alertCard.setMinimumSize(new Dimension(0,132));alertsContent.setOpaque(false);alertsContent.setLayout(new BoxLayout(alertsContent,BoxLayout.Y_AXIS));left.add(alertCard,BorderLayout.SOUTH);columns.add(left,c);
        c.gridx=1;c.weightx=0;c.insets=new Insets(0,0,0,0);homeDetails.setPreferredSize(new Dimension(400,1));columns.add(homeDetails,c);page.add(columns,BorderLayout.CENTER);return page;
    }
    private JPanel buildLinesPage(){JPanel page=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));page.setOpaque(false);page.add(lineSelectorLines,BorderLayout.NORTH);JScrollPane scroll=new JScrollPane(linesContent);styleScroll(scroll);linesContent.setOpaque(false);linesContent.setLayout(new BoxLayout(linesContent,BoxLayout.Y_AXIS));page.add(scroll,BorderLayout.CENTER);return page;}
    private JPanel buildPlanningPage(){JPanel page=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));page.setOpaque(false);page.add(lineSelectorPlanning,BorderLayout.NORTH);JLabel note=new JLabel("DEMO-* trips are simulated, non-official times; all planned times are read from the server.");note.setForeground(CityMoveTokens.TEXT_SECONDARY);note.setFont(CityMoveTokens.font(Font.PLAIN,12));Card card=card("SCHEDULED TRIPS","Planned station times · live estimates remain separate");JPanel body=new JPanel(new BorderLayout(0,10));body.setOpaque(false);body.add(note,BorderLayout.NORTH);JScrollPane scroll=new JScrollPane(planningContent);styleScroll(scroll);scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);scroll.getVerticalScrollBar().setUnitIncrement(16);planningContent.setOpaque(false);planningContent.setLayout(new BoxLayout(planningContent,BoxLayout.Y_AXIS));body.add(scroll,BorderLayout.CENTER);card.add(body,BorderLayout.CENTER);page.add(card,BorderLayout.CENTER);return page;}
    private JPanel buildStationsPage(){
        JPanel page=new JPanel(new BorderLayout(0,12));page.setOpaque(false);
        JPanel controls=new JPanel(new BorderLayout(8,8));controls.setOpaque(false);
        controls.add(lineSelectorStations,BorderLayout.NORTH);
        JPanel stationChoice=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));stationChoice.setOpaque(false);
        JLabel label=new JLabel("Station");label.setForeground(CityMoveTokens.NAVY);label.setFont(CityMoveTokens.font(Font.BOLD,13));stationChoice.add(label);
        stationPicker.setPreferredSize(new Dimension(260,36));
        stationPicker.addActionListener(e->{StationOption option=(StationOption)stationPicker.getSelectedItem();if(option!=null){selectedStationId=option.id;ensureEtasFor(Collections.singletonList(option.id));refreshTimetable();}});
        stationChoice.add(stationPicker);controls.add(stationChoice,BorderLayout.CENTER);
        page.add(controls,BorderLayout.NORTH);

        Card timetable=card("TIMETABLE & LIVE ARRIVALS","Planned times and live estimates");
        scheduleTitle.setFont(CityMoveTokens.font(Font.BOLD,12));scheduleTitle.setForeground(CityMoveTokens.TEXT_SECONDARY);
        realtimeTitle.setFont(CityMoveTokens.font(Font.BOLD,12));realtimeTitle.setForeground(CityMoveTokens.TEXT_SECONDARY);
        scheduledDepartures.setOpaque(false);scheduledDepartures.setLayout(new BoxLayout(scheduledDepartures,BoxLayout.Y_AXIS));
        realtimeArrivals.setOpaque(false);realtimeArrivals.setLayout(new BoxLayout(realtimeArrivals,BoxLayout.Y_AXIS));

        JScrollPane scheduledScroll=new JScrollPane(scheduledDepartures);styleScroll(scheduledScroll);
        scheduledScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scheduledScroll.getVerticalScrollBar().setUnitIncrement(16);
        JPanel scheduledSection=new JPanel(new BorderLayout(0,6));scheduledSection.setOpaque(false);
        scheduledSection.add(scheduleTitle,BorderLayout.NORTH);scheduledSection.add(scheduledScroll,BorderLayout.CENTER);
        scheduledSection.setMinimumSize(new Dimension(0,84));

        JScrollPane realtimeScroll=new JScrollPane(realtimeArrivals);styleScroll(realtimeScroll);
        realtimeScroll.getVerticalScrollBar().setUnitIncrement(16);
        realtimeScroll.getHorizontalScrollBar().setUnitIncrement(16);
        JPanel realtimeSection=new JPanel(new BorderLayout(0,6));realtimeSection.setOpaque(false);
        realtimeSection.add(realtimeTitle,BorderLayout.NORTH);realtimeSection.add(realtimeScroll,BorderLayout.CENTER);
        realtimeSection.setMinimumSize(new Dimension(0,126));

        JPanel sections=new JPanel(new GridBagLayout());sections.setOpaque(false);
        GridBagConstraints tc=new GridBagConstraints();tc.gridx=0;tc.weightx=1;tc.fill=GridBagConstraints.BOTH;
        tc.gridy=0;tc.weighty=0.36;tc.insets=new Insets(0,0,10,0);sections.add(scheduledSection,tc);
        tc.gridy=1;tc.weighty=0.64;tc.insets=new Insets(0,0,0,0);sections.add(realtimeSection,tc);
        timetable.add(sections,BorderLayout.CENTER);
        timetable.setMinimumSize(new Dimension(0,250));

        JScrollPane scroll=new JScrollPane(stationsContent);styleScroll(scroll);
        scroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        stationsContent.setOpaque(false);stationsContent.setLayout(new BoxLayout(stationsContent,BoxLayout.Y_AXIS));

        JPanel body=new JPanel(new GridBagLayout());body.setOpaque(false);
        GridBagConstraints bc=new GridBagConstraints();bc.gridx=0;bc.weightx=1;bc.fill=GridBagConstraints.BOTH;
        bc.gridy=0;bc.weighty=0.60;bc.insets=new Insets(0,0,12,0);body.add(timetable,bc);
        bc.gridy=1;bc.weighty=0.40;bc.insets=new Insets(0,0,0,0);body.add(scroll,bc);
        page.add(body,BorderLayout.CENTER);return page;
    }
    private JPanel buildMapPage(){JPanel page=new JPanel(new BorderLayout(0,CityMoveTokens.SPACE_16));page.setOpaque(false);page.add(lineSelectorMap,BorderLayout.NORTH);Card card=card("NETWORK MAP",null);mapHolder.setOpaque(false);fullMap.setPreferredSize(new Dimension(900,560));mapHolder.add(fullMap,BorderLayout.CENTER);card.add(mapHolder,BorderLayout.CENTER);page.add(card,BorderLayout.CENTER);return page;}
    private Card card(String title,String hint){Card card=new Card(new BorderLayout(0,12));JPanel heading=new JPanel(new BorderLayout());heading.setOpaque(false);JLabel label=new JLabel(title);label.setForeground(CityMoveTokens.TEXT_SECONDARY);label.setFont(CityMoveTokens.font(Font.BOLD,CityMoveTokens.FONT_CARD_LABEL));heading.add(label,BorderLayout.WEST);if(hint!=null){JLabel detail=new JLabel(hint);detail.setForeground(CityMoveTokens.TEXT_SECONDARY);detail.setFont(CityMoveTokens.font(Font.PLAIN,12));heading.add(detail,BorderLayout.EAST);}card.add(heading,BorderLayout.NORTH);return card;}
    private static void styleScroll(JScrollPane scroll){scroll.setBorder(BorderFactory.createEmptyBorder());scroll.getViewport().setOpaque(false);scroll.setOpaque(false);}

    public void connect(){
        if(closing||!connectionAttemptInFlight.compareAndSet(false,true))return;
        loadingNetwork=true;setConnection(ConnectionBadge.State.RECONNECTING,connectionFailed?"Reconnecting...":"Connecting...");if(!connectionFailed)setMessage(null);liveStatus.setText("Loading network information...");refreshAllPages();
        connectionWorker=new SwingWorker<NetworkSnapshot,Void>(){
            protected NetworkSnapshot doInBackground()throws Exception{if(connectionLoader!=null)return connectionLoader.load();Properties properties=new Properties();properties.setProperty("com.sun.CORBA.transport.ORBSocketFactoryClass",PassengerCorbaSocketFactory.class.getName());properties.setProperty("com.sun.CORBA.transport.ORBTCPReadTimeouts","5000:5000:5000:1");CorbaSession opened=CorbaSession.connect(corbaHost,corbaPort,properties);try{PassengerService passenger=opened.passengerService();LineDTO[] networkLines=passenger.getLines();return loadNetwork(opened,passenger,networkLines);}catch(Exception e){opened.closeWithoutWaiting();throw e;}}
            protected void done(){connectionAttemptInFlight.set(false);loadingNetwork=false;if(closing)return;try{NetworkSnapshot snapshot=get();session=snapshot.session;service=snapshot.service;dataLoaded=true;connectionFailed=false;lastEtaRefresh=System.currentTimeMillis();applySnapshot(snapshot);updateConnectionBadge();liveStatus.setText("Live route, station and bus information.");setMessage(null);startLiveUpdates();}catch(Exception ex){showFailure(unwrap(ex));refreshAllPages();}}
        };connectionWorker.execute();
    }
    private NetworkSnapshot loadNetwork(CorbaSession opened,PassengerService passenger,LineDTO[] networkLines)throws Exception{
        Map<String,StationDTO> stops=new LinkedHashMap<String,StationDTO>();Map<String,BusDTO> busesFound=new LinkedHashMap<String,BusDTO>();
        if(networkLines!=null)for(LineDTO line:networkLines)if(line!=null&&line.id!=null){StationDTO[] routeStops=passenger.getStationsForLine(line.id);BusDTO[] routeBuses=passenger.getBusesForLine(line.id);if(routeStops!=null)for(StationDTO s:routeStops)if(s!=null&&s.id!=null)stops.put(s.id,s);if(routeBuses!=null)for(BusDTO b:routeBuses)if(b!=null&&b.id!=null)busesFound.put(b.id,b);}
        String defaultLine=null;if(networkLines!=null)for(LineDTO line:networkLines)if(line!=null&&line.id!=null){defaultLine=line.id;break;}
        Map<String,List<EtaDTO>> arrivals=new LinkedHashMap<String,List<EtaDTO>>();
        Map<String,List<ScheduledArrivalDTO>> scheduled=new LinkedHashMap<String,List<ScheduledArrivalDTO>>();
        boolean scheduleSupported=defaultLine!=null;
        if(defaultLine!=null)for(String stationId:stationIds(networkLines,defaultLine)){
            arrivals.put(stationId,requestEtas(passenger,stationId));
            if(scheduleSupported){
                PassengerScheduleCompatibility.Result query=PassengerScheduleCompatibility.request(
                        ()->passenger.getScheduledArrivals(stationId));
                if(query.supported)scheduled.put(stationId,query.arrivals);
                else{scheduleSupported=false;scheduled.clear();}
            }
        }
        return new NetworkSnapshot(opened,passenger,networkLines,new ArrayList<StationDTO>(stops.values()),
                new ArrayList<BusDTO>(busesFound.values()),arrivals,scheduled,scheduleSupported);
    }
    private List<EtaDTO> requestEtas(PassengerService passenger,String stationId){try{EtaDTO[] result=passenger.getEstimatedArrivals(stationId);etaUnavailableStations.remove(stationId);List<EtaDTO> values=new ArrayList<EtaDTO>();if(result!=null)for(EtaDTO eta:result)if(eta!=null)values.add(eta);return values;}catch(Exception unavailable){etaUnavailableStations.add(stationId);return Collections.emptyList();}}
    private void applySnapshot(NetworkSnapshot snapshot){lineById.clear();stationById.clear();busById.clear();etaByStation.clear();scheduledByStation.clear();if(snapshot.lines!=null)for(LineDTO line:snapshot.lines)if(line!=null&&line.id!=null)lineById.put(line.id,line);for(StationDTO station:snapshot.stations)stationById.put(station.id,station);for(BusDTO bus:snapshot.buses)busById.put(bus.id,bus);etaByStation.putAll(snapshot.etas);scheduledByStation.putAll(snapshot.scheduled);scheduledArrivalsSupported=snapshot.scheduleSupported;selectedLineId=lineById.isEmpty()?null:lineById.keySet().iterator().next();rebuildSelectors();updateMaps();refreshAllPages();}
    private void rebuildSelectors(){rebuildLineSelector(lineSelectorHome);rebuildLineSelector(lineSelectorMap);rebuildLineSelector(lineSelectorLines);rebuildLineSelector(lineSelectorStations);rebuildLineSelector(lineSelectorPlanning);rebuildStationPicker();}
    private void rebuildStationPicker(){StationOption selected=null;stationPicker.removeAllItems();for(StationDTO station:stationsForLine(selectedLineId)){StationOption option=new StationOption(station.id,safe(station.name));stationPicker.addItem(option);if(station.id.equals(selectedStationId))selected=option;}if(selected==null&&stationPicker.getItemCount()>0){selected=stationPicker.getItemAt(0);selectedStationId=selected.id;}if(selected!=null)stationPicker.setSelectedItem(selected);refreshTimetable();}
    private void rebuildLineSelector(JPanel host){host.removeAll();JLabel title=new JLabel("Choose a line");title.setForeground(CityMoveTokens.NAVY);title.setFont(CityMoveTokens.font(Font.BOLD,15));host.add(title);int index=0;for(LineDTO line:lineById.values()){final String id=line.id;LineSelectorButton b=new LineSelectorButton(lineLabel(line));b.setSelected(id.equals(selectedLineId));b.setIcon(new LineColorIcon(lineColor(line)));b.setIconTextGap(8);b.setFont(CityMoveTokens.font(Font.BOLD,14));b.setFocusPainted(true);b.setBorder(BorderFactory.createEmptyBorder(0,17,0,17));Dimension natural=b.getPreferredSize();b.setPreferredSize(new Dimension(Math.max(124,natural.width),40));b.setMinimumSize(new Dimension(124,40));b.setOpaque(false);b.setContentAreaFilled(false);b.setActionCommand(id);b.getAccessibleContext().setAccessibleName("Select "+lineLabel(line));b.addActionListener(e->selectLine(e.getActionCommand()));host.add(b);index++;}if(index==0)host.add(new JLabel("—"));host.revalidate();host.repaint();}
    private void selectLine(String id){if(id==null||id.equals(selectedLineId))return;selectedLineId=id;selectedStationId=null;rebuildSelectors();updateMaps();refreshHome();refreshLinesPage();refreshPlanningPage();loadSelectedLineEtas();}
    private void loadSelectedLineEtas(){List<String> ids=stationIdsArray(selectedLineId);ensureEtasFor(ids);}
    private void ensureEtasFor(List<String> ids){if(service==null||ids.isEmpty())return;List<String> missing=new ArrayList<String>();for(String id:ids)if(!etaByStation.containsKey(id)||(Boolean.TRUE.equals(scheduledArrivalsSupported)&&!scheduledByStation.containsKey(id)))missing.add(id);if(missing.isEmpty())return;requestArrivalBatch(missing,false);}
    private void requestArrivalBatch(final List<String> stationIds,final boolean replace){final PassengerService current=service;if(current==null||!etaRefreshInFlight.compareAndSet(false,true))return;new SwingWorker<ArrivalBatch,Void>(){protected ArrivalBatch doInBackground()throws Exception{Map<String,List<EtaDTO>> etas=new LinkedHashMap<String,List<EtaDTO>>();Map<String,List<ScheduledArrivalDTO>> scheduled=new LinkedHashMap<String,List<ScheduledArrivalDTO>>();boolean supported=Boolean.TRUE.equals(scheduledArrivalsSupported);for(String id:stationIds){etas.put(id,requestEtas(current,id));if(supported){PassengerScheduleCompatibility.Result query=PassengerScheduleCompatibility.request(()->current.getScheduledArrivals(id));if(query.supported)scheduled.put(id,query.arrivals);else{supported=false;scheduled.clear();}}}return new ArrivalBatch(etas,scheduled,supported);}protected void done(){etaRefreshInFlight.set(false);if(closing||service!=current)return;try{ArrivalBatch result=get();for(Map.Entry<String,List<EtaDTO>> e:result.etas.entrySet())etaByStation.put(e.getKey(),e.getValue());if(Boolean.TRUE.equals(scheduledArrivalsSupported)&&!result.scheduleSupported){scheduledArrivalsSupported=Boolean.FALSE;scheduledByStation.clear();}else if(result.scheduleSupported){scheduledArrivalsSupported=Boolean.TRUE;scheduledByStation.putAll(result.scheduled);}lastEtaRefresh=System.currentTimeMillis();updateConnectionBadge();refreshHome();refreshStationsPage();refreshPlanningPage();List<String> missing=new ArrayList<String>();for(String id:stationIdsArray(selectedLineId))if(!etaByStation.containsKey(id)||(Boolean.TRUE.equals(scheduledArrivalsSupported)&&!scheduledByStation.containsKey(id)))missing.add(id);if(!missing.isEmpty())requestArrivalBatch(missing,false);}catch(Exception ex){showFailure(unwrap(ex));}}}.execute();}

    private void startLiveUpdates(){if(liveTimer!=null)liveTimer.stop();liveTimer=new Timer(2000,e->refreshBuses());liveTimer.start();}
    private void refreshBuses(){final PassengerService current=service;if(current==null||closing||!busRefreshInFlight.compareAndSet(false,true))return;final List<String> lineIds=new ArrayList<String>(lineById.keySet());new SwingWorker<List<BusDTO>,Void>(){protected List<BusDTO> doInBackground()throws Exception{Map<String,BusDTO> result=new LinkedHashMap<String,BusDTO>();for(String id:lineIds){BusDTO[] buses=current.getBusesForLine(id);if(buses!=null)for(BusDTO bus:buses)if(bus!=null&&bus.id!=null)result.put(bus.id,bus);}return new ArrayList<BusDTO>(result.values());}protected void done(){busRefreshInFlight.set(false);if(closing||service!=current)return;try{busById.clear();for(BusDTO bus:get())busById.put(bus.id,bus);updateMaps();refreshHome();refreshLinesPage();refreshStationsPage();setMessage(null);if(System.currentTimeMillis()-lastEtaRefresh>15000L)requestArrivalBatch(stationIdsArray(selectedLineId),true);}catch(Exception ex){showFailure(unwrap(ex));}}}.execute();}
    private void updateMaps(){LineDTO[] allLines=lineById.values().toArray(new LineDTO[lineById.size()]);StationDTO[] allStations=stationById.values().toArray(new StationDTO[stationById.size()]);BusDTO[] allBuses=busById.values().toArray(new BusDTO[busById.size()]);homeMap.setNetwork(allLines,allStations,allBuses);homeMap.setLineFilter(selectedLineId);fullMap.setNetwork(allLines,allStations,allBuses);fullMap.setLineFilter(selectedLineId);if(selectedStationId!=null){homeMap.selectStation(selectedStationId,false);fullMap.selectStation(selectedStationId,false);}}

    private void refreshAllPages(){refreshHome();refreshLinesPage();refreshStationsPage();refreshPlanningPage();}
    private JPanel buildNextBus(){JPanel p=new JPanel(new BorderLayout(12,4));p.setOpaque(false);EtaDTO eta=nextEtaForLine(selectedLineId);JPanel left=new JPanel();left.setOpaque(false);left.setLayout(new BoxLayout(left,BoxLayout.Y_AXIS));String busId=eta==null?"—":safe(eta.busId);String station=eta==null?(!dataLoaded?"Arrival information unavailable.":"No bus expected."):stationName(eta.stationId);JLabel route=new JLabel("<html><div style='width:190px'>"+html(busId)+" &rarr; "+html(station)+"</div></html>");route.setForeground(Color.WHITE);route.setFont(CityMoveTokens.font(Font.BOLD,16));route.setToolTipText(busId+" → "+station);left.add(route);p.add(left,BorderLayout.CENTER);JPanel right=new JPanel();right.setOpaque(false);right.setLayout(new BoxLayout(right,BoxLayout.Y_AXIS));JLabel value=new JLabel(eta==null?"—":eta.estimatedMinutes+" min");value.setForeground(Color.WHITE);value.setFont(CityMoveTokens.font(Font.BOLD,36));JLabel caption=new JLabel(loadingNetwork?"Loading arrival estimate...":eta==null?"Arrival estimate unavailable.":"Estimated by server");caption.setForeground(CityMoveTokens.ACCENT_LIGHT);caption.setFont(CityMoveTokens.font(Font.PLAIN,12));right.add(value);right.add(caption);p.add(right,BorderLayout.EAST);return p;}
    private JPanel stationTimeline(){JPanel rows=new JPanel();rows.setOpaque(false);rows.setLayout(new BoxLayout(rows,BoxLayout.Y_AXIS));List<StationDTO> ordered=stationsForLine(selectedLineId);if(ordered.isEmpty()){rows.add(new EmptyState(loadingNetwork?"Loading stations...":"Station information is unavailable.",null));return rows;}for(StationDTO station:ordered){final String id=station.id;EtaDTO eta=nextEtaAt(id,selectedLineId);JPanel row=new JPanel(new BorderLayout(8,0));row.setOpaque(id.equals(selectedStationId));row.setBackground(CityMoveTokens.ACCENT_TINT);row.setBorder(BorderFactory.createEmptyBorder(0,10,0,10));JLabel name=new JLabel(safe(station.name));name.setForeground(CityMoveTokens.NAVY);name.setFont(CityMoveTokens.font(Font.PLAIN,14));JPanel copy=new JPanel(new BorderLayout(8,0));copy.setOpaque(false);copy.add(new StationMarker(lineColor(lineById.get(selectedLineId))),BorderLayout.WEST);copy.add(name,BorderLayout.CENTER);JLabel time=new JLabel(eta==null?"—":eta.estimatedMinutes+" min");time.setForeground(eta==null?CityMoveTokens.TEXT_SECONDARY:CityMoveTokens.ACCENT_TEXT);time.setFont(CityMoveTokens.font(Font.BOLD,14));row.add(copy,BorderLayout.CENTER);row.add(time,BorderLayout.EAST);row.setPreferredSize(new Dimension(300,38));row.setMaximumSize(new Dimension(Integer.MAX_VALUE,38));row.setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));row.addMouseListener(new java.awt.event.MouseAdapter(){public void mouseClicked(java.awt.event.MouseEvent e){selectedStationId=id;homeMap.selectStation(id,false);fullMap.selectStation(id,false);refreshHome();}});rows.add(row);}return rows;}
    private JPanel availableBuses(){JPanel rows=new JPanel();rows.setOpaque(false);rows.setLayout(new BoxLayout(rows,BoxLayout.Y_AXIS));List<BusDTO> routeBuses=busesForLine(selectedLineId,false);if(routeBuses.isEmpty()){rows.add(new EmptyState(loadingNetwork?"Loading buses...":"Bus information is unavailable.",null));return rows;}for(BusDTO bus:routeBuses){JPanel row=new JPanel(new BorderLayout(8,0));row.setOpaque(false);row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(6,0,6,12)));JLabel id=new JLabel(safe(bus.id));id.setForeground(CityMoveTokens.NAVY);id.setFont(CityMoveTokens.font(Font.BOLD,15));row.add(id,BorderLayout.WEST);JLabel next=new JLabel("Next: "+stationName(bus.targetStationId));next.setForeground(CityMoveTokens.TEXT_BODY_2);next.setFont(CityMoveTokens.font(Font.PLAIN,13));next.setToolTipText(next.getText());row.add(next,BorderLayout.CENTER);JPanel right=new JPanel(new BorderLayout(8,0));right.setOpaque(false);right.add(passengerStatus(bus.status),BorderLayout.CENTER);EtaDTO eta=nextEtaForBus(bus.id,bus.lineId);JLabel etaLabel=new JLabel(eta==null?"ETA —":"ETA "+eta.estimatedMinutes+" min");etaLabel.setForeground(eta==null?CityMoveTokens.TEXT_SECONDARY:CityMoveTokens.ACCENT_TEXT);etaLabel.setFont(CityMoveTokens.font(Font.BOLD,14));right.add(etaLabel,BorderLayout.EAST);row.add(right,BorderLayout.EAST);rows.add(row);}return rows;}
    private void refreshAlerts(){alertsContent.removeAll();if(publicAlerts.isEmpty()){String empty=jmsConnected?"No service alerts.":"Public alerts are unavailable while offline.";alertsContent.add(new EmptyState(empty,null));}else{for(AlertMessage alert:publicAlerts){JPanel row=new JPanel(new BorderLayout(10,0));row.setOpaque(false);row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(8,12,8,12)));row.add(new StatusBadge(alertKind(alert),alertTone(alert)),BorderLayout.WEST);String lineName=lineNameForBus(alert.getBusId());JLabel text=new JLabel(friendlyAlert(alert,lineName));text.setForeground(CityMoveTokens.NAVY);text.setFont(CityMoveTokens.font(Font.PLAIN,13));row.add(text,BorderLayout.CENTER);alertsContent.add(row);}}alertsContent.revalidate();alertsContent.repaint();}
    private void refreshLinesPage(){linesContent.removeAll();if(lineById.isEmpty()){linesContent.add(new EmptyState(loadingNetwork?"Loading lines...":"No lines are available.",null));}for(LineDTO line:lineById.values()){String title=lineLabel(line)+(line.id.equals(selectedLineId)?" · Selected":"");Card card=card(title,null);JPanel body=new JPanel();body.setOpaque(false);body.setLayout(new BoxLayout(body,BoxLayout.Y_AXIS));body.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);LineChip chip=lineChip(line);chip.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);body.add(chip);JLabel stops=new JLabel(stationChain(line));stops.setForeground(CityMoveTokens.TEXT_SECONDARY);stops.setFont(CityMoveTokens.font(Font.PLAIN,13));stops.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);body.add(Box.createVerticalStrut(8));body.add(stops);List<BusDTO> attached=busesForLine(line.id,true);JPanel busList=new JPanel(new WrapLayout(FlowLayout.LEFT,8,6));busList.setOpaque(false);busList.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);if(attached.isEmpty())busList.add(new JLabel("Buses: —"));else for(BusDTO bus:attached){busList.add(new JLabel(safe(bus.id)));busList.add(passengerStatus(bus.status));}body.add(busList);card.add(body,BorderLayout.CENTER);card.setMaximumSize(new Dimension(Integer.MAX_VALUE,Math.max(190,card.getPreferredSize().height+24)));linesContent.add(card);linesContent.add(Box.createVerticalStrut(12));}linesContent.revalidate();linesContent.repaint();}
    private void refreshPlanningPage(){
        if(planningContent==null)return;
        planningContent.removeAll();
        if(!Boolean.TRUE.equals(scheduledArrivalsSupported)){
            planningContent.add(new EmptyState(dataLoaded?"Server planning is unavailable. Simulated fallback times are labeled on Stations & arrivals.":"Waiting for server planning information.",null));
        }else{
            LineDTO line=lineById.get(selectedLineId);
            Map<String,List<ScheduledArrivalDTO>> trips=new LinkedHashMap<String,List<ScheduledArrivalDTO>>();
            Set<String> seen=new LinkedHashSet<String>();
            for(String stationId:stationIdsArray(selectedLineId)){
                List<ScheduledArrivalDTO> arrivals=scheduledByStation.get(stationId);
                if(arrivals==null)continue;
                for(ScheduledArrivalDTO arrival:arrivals){
                    if(arrival==null||!selectedLineId.equals(arrival.lineId)||arrival.tripId==null)continue;
                    String key=arrival.tripId+"|"+arrival.stationId;
                    if(seen.add(key)){List<ScheduledArrivalDTO> stops=trips.get(arrival.tripId);if(stops==null){stops=new ArrayList<ScheduledArrivalDTO>();trips.put(arrival.tripId,stops);}stops.add(arrival);}
                }
            }
            if(trips.isEmpty())planningContent.add(new EmptyState("No scheduled demonstration trips are available for this line.",null));
            int renderedTrips=0;
            boolean incompleteTrips=false;
            for(Map.Entry<String,List<ScheduledArrivalDTO>> tripEntry:trips.entrySet()){
                final LineDTO selectedLine=line;
                List<ScheduledArrivalDTO> stops=tripEntry.getValue();
                Collections.sort(stops,new Comparator<ScheduledArrivalDTO>(){public int compare(ScheduledArrivalDTO a,ScheduledArrivalDTO b){return Integer.compare(stationIds(selectedLine).indexOf(a.stationId),stationIds(selectedLine).indexOf(b.stationId));}});
                if(stops.isEmpty())continue;
                if(!PassengerScheduledTripDisplay.hasContiguousRemainingStops(stops,selectedLine)){
                    incompleteTrips=true;
                    continue;
                }
                ScheduledArrivalDTO first=stops.get(0),last=stops.get(stops.size()-1);
                Card tripCard=card("TRIP · "+safe(first.tripId),safe(first.busId)+" · "+lineLabel(line));
                JPanel details=new JPanel();details.setOpaque(false);details.setLayout(new BoxLayout(details,BoxLayout.Y_AXIS));
                JLabel endpoints=new JLabel(stationName(first.stationId)+"  →  "+stationName(last.stationId)+"     "+plannedClock(first.plannedArrivalAtEpochMillis)+" – "+plannedClock(last.plannedArrivalAtEpochMillis));
                endpoints.setForeground(CityMoveTokens.NAVY);endpoints.setFont(CityMoveTokens.font(Font.BOLD,14));details.add(endpoints);details.add(Box.createVerticalStrut(8));
                for(ScheduledArrivalDTO stop:stops){JPanel stopRow=new JPanel(new BorderLayout(10,0));stopRow.setOpaque(false);JLabel stopName=new JLabel(stationName(stop.stationId));stopName.setForeground(CityMoveTokens.TEXT_BODY_2);JLabel time=new JLabel(plannedClock(stop.plannedArrivalAtEpochMillis));time.setForeground(CityMoveTokens.ACCENT_TEXT);time.setFont(CityMoveTokens.font(Font.BOLD,13));stopRow.add(stopName,BorderLayout.CENTER);stopRow.add(time,BorderLayout.EAST);details.add(stopRow);}
                tripCard.add(details,BorderLayout.CENTER);tripCard.setMaximumSize(new Dimension(Integer.MAX_VALUE,Math.max(160,tripCard.getPreferredSize().height+24)));planningContent.add(tripCard);planningContent.add(Box.createVerticalStrut(12));renderedTrips++;
            }
            if(renderedTrips==0&&incompleteTrips)planningContent.add(new EmptyState("Complete planned stop details are loading or unavailable.",null));
            else if(renderedTrips>0&&incompleteTrips)planningContent.add(new EmptyState("Some planned trips have incomplete stop details.",null));
        }
        planningContent.revalidate();planningContent.repaint();
    }
    private static String plannedClock(long epochMillis){return epochMillis<=0?"—":java.time.format.DateTimeFormatter.ofPattern("HH:mm").withZone(DISPLAY_ZONE).format(java.time.Instant.ofEpochMilli(epochMillis));}
    private void refreshStationsPage(){stationsContent.removeAll();if(stationById.isEmpty()){stationsContent.add(new EmptyState(loadingNetwork?"Loading stations...":"No stations are available.",null));refreshTimetable();return;}for(StationDTO station:stationById.values()){Card row=new Card(new BorderLayout(12,0));JPanel copy=new JPanel();copy.setOpaque(false);copy.setLayout(new BoxLayout(copy,BoxLayout.Y_AXIS));copy.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);JLabel name=new JLabel(safe(station.name));name.setForeground(CityMoveTokens.NAVY);name.setFont(CityMoveTokens.font(Font.BOLD,14));name.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);JLabel coordinates=new JLabel("("+formatCoordinate(station.x)+", "+formatCoordinate(station.y)+")");coordinates.setForeground(CityMoveTokens.TEXT_SECONDARY);coordinates.setFont(CityMoveTokens.font(Font.PLAIN,12));JPanel metadata=new JPanel(new BorderLayout(8,0));metadata.setOpaque(false);metadata.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);metadata.add(coordinates,BorderLayout.WEST);JPanel associations=new JPanel(new FlowLayout(FlowLayout.LEFT,6,0));associations.setOpaque(false);for(LineDTO line:linesForStation(station.id)){LineChip chip=lineChip(line);chip.setAlignmentY(java.awt.Component.CENTER_ALIGNMENT);associations.add(chip);}if(associations.getComponentCount()==0)associations.add(new JLabel("—"));metadata.add(associations,BorderLayout.CENTER);copy.add(name);copy.add(Box.createVerticalStrut(4));copy.add(metadata);row.add(copy,BorderLayout.CENTER);EtaDTO eta=nextEtaAt(station.id,null);JLabel arrival=new JLabel(eta==null?"—":eta.estimatedMinutes+" min");arrival.setForeground(eta==null?CityMoveTokens.TEXT_SECONDARY:CityMoveTokens.ACCENT_TEXT);arrival.setFont(CityMoveTokens.font(Font.BOLD,14));row.add(arrival,BorderLayout.EAST);row.setPreferredSize(new Dimension(0,78));row.setMaximumSize(new Dimension(Integer.MAX_VALUE,78));stationsContent.add(row);stationsContent.add(Box.createVerticalStrut(8));}stationsContent.revalidate();stationsContent.repaint();refreshTimetable();}
    private void refreshTimetable(){
        if(scheduledDepartures==null||realtimeArrivals==null)return;
        scheduledDepartures.removeAll();realtimeArrivals.removeAll();
        boolean useDemo=Boolean.FALSE.equals(scheduledArrivalsSupported);
        scheduleTitle.setText(useDemo?"DEMO PLANNING — SIMULATED DATA":Boolean.TRUE.equals(scheduledArrivalsSupported)?"PLANNED ARRIVALS — SERVER":"PLANNED ARRIVALS — UNAVAILABLE");
        realtimeTitle.setText("LIVE BUS ARRIVALS");
        LocalTime localNow=LocalTime.now(DISPLAY_ZONE);long nowMillis=System.currentTimeMillis();LineDTO line=lineById.get(selectedLineId);
        int plannedCount=0;
        if(useDemo){List<LocalTime> planned=demoSchedule.nextDepartures(line,selectedStationId,localNow,4);if(planned.isEmpty())scheduledDepartures.add(new EmptyState("No more simulated departures today.",null));else for(LocalTime time:planned)addTimetableRow(scheduledDepartures,DemoSchedule.format(time)+"   ·   "+DemoSchedule.countdown(time,localNow),"Simulated");}
        else if(Boolean.TRUE.equals(scheduledArrivalsSupported)){for(ScheduledArrivalDTO arrival:scheduledAt(selectedStationId,selectedLineId)){PassengerScheduledArrivalDisplay.Row display=PassengerScheduledArrivalDisplay.create(arrival,selectedLineId,selectedStationId,nowMillis);addTimetableRow(scheduledDepartures,display.plannedArrival+"   ·   "+display.plannedRemaining,display.busId);plannedCount++;}if(plannedCount==0)scheduledDepartures.add(new EmptyState("No upcoming planned arrival at this station.",null));}
        else scheduledDepartures.add(new EmptyState(dataLoaded?"Planned schedule is unavailable.":"Waiting for server schedule information.",null));
        addRealtimeTableHeader();Set<String> exactEtaBuses=new LinkedHashSet<String>();int count=0;
        if(Boolean.TRUE.equals(scheduledArrivalsSupported))for(ScheduledArrivalDTO arrival:scheduledAt(selectedStationId,selectedLineId)){
            PassengerScheduledArrivalDisplay.Row row=PassengerScheduledArrivalDisplay.create(arrival,selectedLineId,selectedStationId,nowMillis);addRealtimeTableRow(row);count++;
            if(arrival.etaAvailable&&arrival.busId!=null)exactEtaBuses.add(arrival.busId);
        }
        for(BusDTO bus:busesForLine(selectedLineId,true)){
            if(bus==null)continue;EtaDTO eta=etaForBusAt(selectedStationId,bus.id,selectedLineId);
            if(eta!=null&&!exactEtaBuses.contains(bus.id)){
                PassengerArrivalDisplay.Row existing=PassengerArrivalDisplay.create(bus,eta,selectedLineId,selectedStationId,localNow);
                PassengerScheduledArrivalDisplay.Row live=PassengerScheduledArrivalDisplay.liveEta(bus.id,bus.status,
                        "Unavailable".equals(existing.estimatedArrival)?null:Integer.valueOf(eta.estimatedMinutes),nowMillis);
                addRealtimeTableRow(live);count++;
            }else if(eta==null&&!hasScheduledBus(selectedStationId,selectedLineId,bus.id)){
                PassengerScheduledArrivalDisplay.Row unavailable=PassengerScheduledArrivalDisplay.liveEta(bus.id,bus.status,null,nowMillis);
                if(etaUnavailableStations.contains(selectedStationId))unavailable=PassengerScheduledArrivalDisplay.liveEta(bus.id,null,null,nowMillis);
                addRealtimeTableRow(unavailable);count++;
            }
        }
        if(count==0){realtimeArrivals.removeAll();realtimeArrivals.add(new EmptyState(!dataLoaded?"Live bus information is unavailable.":"No bus is assigned to this line.",null));}
        scheduledDepartures.revalidate();scheduledDepartures.repaint();realtimeArrivals.revalidate();realtimeArrivals.repaint();
    }
    private void addTimetableRow(JPanel host,String primary,String detail){JPanel row=new JPanel(new BorderLayout(8,0));row.setOpaque(false);row.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(6,0,6,8)));JLabel first=new JLabel(primary);first.setForeground(CityMoveTokens.NAVY);first.setFont(CityMoveTokens.font(Font.BOLD,13));row.add(first,BorderLayout.CENTER);JLabel second=new JLabel(detail);second.setForeground(CityMoveTokens.TEXT_SECONDARY);second.setFont(CityMoveTokens.font(Font.PLAIN,12));row.add(second,BorderLayout.EAST);row.setMaximumSize(new Dimension(Integer.MAX_VALUE,32));host.add(row);}
    private void addRealtimeTableHeader(){realtimeArrivals.add(arrivalTableRow(new String[]{"BUS","PLANNED","SCHED. LEFT","ETA","EST. ARRIVAL","STATUS","DELAY"},true));}
    private void addRealtimeTableRow(PassengerScheduledArrivalDisplay.Row value){realtimeArrivals.add(arrivalTableRow(new String[]{value.busId,value.plannedArrival,value.plannedRemaining,value.eta,value.estimatedArrival,value.status,value.delay},false));}
    private JPanel arrivalTableRow(String[] values,boolean header){JPanel row=new JPanel(new GridBagLayout());row.setOpaque(false);row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(6,4,6,4)));double[] widths={0.10,0.11,0.13,0.13,0.14,0.16,0.23};for(int i=0;i<values.length;i++){JLabel cell=new JLabel(values[i]);cell.setForeground(header?CityMoveTokens.TEXT_SECONDARY:CityMoveTokens.NAVY);cell.setFont(CityMoveTokens.font(header?Font.BOLD:Font.PLAIN,header?11:12));cell.setToolTipText(values[i]);GridBagConstraints c=new GridBagConstraints();c.gridx=i;c.gridy=0;c.weightx=widths[i];c.fill=GridBagConstraints.HORIZONTAL;c.anchor=GridBagConstraints.WEST;c.insets=new Insets(0,i==0?0:6,0,4);row.add(cell,c);}row.setAlignmentX(java.awt.Component.LEFT_ALIGNMENT);row.setMinimumSize(new Dimension(560,32));row.setPreferredSize(new Dimension(620,32));row.setMaximumSize(new Dimension(Integer.MAX_VALUE,32));return row;}
    private void addRealtimeTableRow(String bus,String remaining,String status,String arrival,String delay){realtimeArrivals.add(arrivalTableRow(new String[]{bus,"—","—",remaining,arrival,status,delay},false));}
    private List<ScheduledArrivalDTO> scheduledAt(String stationId,String lineId){List<ScheduledArrivalDTO> values=scheduledByStation.get(stationId);if(values==null)return Collections.emptyList();List<ScheduledArrivalDTO> result=new ArrayList<ScheduledArrivalDTO>();for(ScheduledArrivalDTO arrival:values)if(PassengerScheduledArrivalDisplay.matches(arrival,lineId,stationId))result.add(arrival);return result;}
    private boolean hasScheduledBus(String stationId,String lineId,String busId){for(ScheduledArrivalDTO arrival:scheduledAt(stationId,lineId))if(busId!=null&&busId.equals(arrival.busId))return true;return false;}
    private EtaDTO etaForBusAt(String stationId,String busId,String lineId){List<EtaDTO> values=etaByStation.get(stationId);if(values==null)return null;for(EtaDTO eta:values)if(eta!=null&&busId!=null&&busId.equals(eta.busId)&&lineId!=null&&lineId.equals(eta.lineId)&&stationId.equals(eta.stationId))return eta;return null;}
    private String statusLabel(BusStatus status){return PassengerArrivalDisplay.status(status);}
    private void refreshHome(){refreshAlerts();refreshOverviewMetrics();refreshHomeDetails();CardLayout mapLayout=(CardLayout)homeMapStage.getLayout();mapLayout.show(homeMapStage,!stationById.isEmpty()?"map":"empty");}
    private void refreshOverviewMetrics(){
        if(homeMetrics==null)return;
        int active=0,delayed=0;for(BusDTO bus:busById.values())if(bus!=null&&bus.status!=null){if(bus.status.value()==BusStatus._EN_SERVICE)active++;else if(bus.status.value()==BusStatus._EN_RETARD)delayed++;}
        EtaDTO next=nextEtaForLine(selectedLineId);
        homeMetrics.removeAll();homeMetrics.add(metricCard("LINES",dataLoaded?String.valueOf(lineById.size()):"—"));homeMetrics.add(metricCard("ACTIVE BUSES",dataLoaded?String.valueOf(active):"—"));homeMetrics.add(metricCard("NEXT ARRIVAL",next==null?"—":next.estimatedMinutes+" min"));homeMetrics.add(metricCard("DELAYED BUSES",dataLoaded?String.valueOf(delayed):"—"));homeMetrics.revalidate();homeMetrics.repaint();
    }
    private Card metricCard(String title,String value){Card card=new Card(new BorderLayout(0,5));card.setBorder(BorderFactory.createEmptyBorder(9,12,9,12));JLabel heading=new JLabel(title);heading.setForeground(CityMoveTokens.TEXT_SECONDARY);heading.setFont(CityMoveTokens.font(Font.BOLD,10));JLabel number=new JLabel(value);number.setForeground(CityMoveTokens.NAVY);number.setFont(CityMoveTokens.font(Font.BOLD,19));card.add(heading,BorderLayout.NORTH);card.add(number,BorderLayout.CENTER);card.setPreferredSize(new Dimension(0,58));return card;}
    private void refreshHomeDetails(){homeDetails.removeAll();JPanel stack=new JPanel();stack.setOpaque(false);stack.setLayout(new BoxLayout(stack,BoxLayout.Y_AXIS));LineDTO line=lineById.get(selectedLineId);String shortLine=line==null?"—":"LINE "+lineNumber(line);stack.add(buildEtaHero(line));stack.add(Box.createVerticalStrut(12));Card stops=card("STATIONS · "+shortLine,"NEXT ARRIVAL");JScrollPane timelineScroll=new JScrollPane(stationTimeline());styleScroll(timelineScroll);timelineScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);int visibleStations=Math.min(4,Math.max(2,stationsForLine(selectedLineId).size()));timelineScroll.setPreferredSize(new Dimension(0,visibleStations*38));stops.add(timelineScroll,BorderLayout.CENTER);stack.add(stops);stack.add(Box.createVerticalStrut(12));Card buses=card("AVAILABLE BUSES · "+shortLine,null);JScrollPane busScroll=new JScrollPane(availableBuses());styleScroll(busScroll);busScroll.setHorizontalScrollBarPolicy(JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);int visibleBuses=Math.min(3,Math.max(1,busesForLine(selectedLineId,false).size()));busScroll.setPreferredSize(new Dimension(0,visibleBuses*38));buses.add(busScroll,BorderLayout.CENTER);stack.add(buses);homeDetails.add(stack,BorderLayout.CENTER);homeDetails.revalidate();homeDetails.repaint();}
    private JPanel buildEtaHero(LineDTO line){JPanel hero=new JPanel(new BorderLayout(0,10)){protected void paintComponent(java.awt.Graphics g){super.paintComponent(g);java.awt.Graphics2D copy=(java.awt.Graphics2D)g.create();copy.setColor(CityMoveTokens.ACCENT);copy.fillRoundRect(0,0,getWidth(),getHeight(),CityMoveTokens.CARD_RADIUS*2,CityMoveTokens.CARD_RADIUS*2);copy.dispose();}};hero.setOpaque(false);hero.setBorder(BorderFactory.createEmptyBorder(16,20,16,20));JLabel heading=new JLabel("NEXT BUS · "+(line==null?"—":"LINE "+lineNumber(line)));heading.setForeground(CityMoveTokens.ACCENT_LIGHT);heading.setFont(CityMoveTokens.font(Font.BOLD,12));hero.add(heading,BorderLayout.NORTH);hero.add(buildNextBus(),BorderLayout.CENTER);return hero;}

    private List<String> stationIds(LineDTO line){List<String> ids=new ArrayList<String>();if(line!=null&&line.stationIds!=null)for(String id:line.stationIds)if(id!=null&&!ids.contains(id))ids.add(id);return ids;}
    private List<String> stationIds(LineDTO[] lines,String id){if(lines!=null)for(LineDTO line:lines)if(line!=null&&id.equals(line.id))return stationIds(line);return Collections.emptyList();}
    private List<String> stationIdsArray(String id){return stationIds(lineById.get(id));}
    private List<StationDTO> stationsForLine(String id){List<StationDTO> values=new ArrayList<StationDTO>();for(String stationId:stationIdsArray(id)){StationDTO s=stationById.get(stationId);if(s!=null)values.add(s);}return values;}
    private List<BusDTO> busesForLine(String id,boolean includeOffline){List<BusDTO> values=new ArrayList<BusDTO>();for(BusDTO b:busById.values())if(id!=null&&id.equals(b.lineId)&&(includeOffline||b.status==null||b.status.value()!=BusStatus._HORS_LIGNE))values.add(b);return values;}
    private List<LineDTO> linesForStation(String id){List<LineDTO> result=new ArrayList<LineDTO>();for(LineDTO line:lineById.values())for(String stationId:stationIds(line))if(stationId.equals(id)){result.add(line);break;}return result;}
    private EtaDTO nextEtaForLine(String lineId){EtaDTO best=null;for(String id:stationIdsArray(lineId)){EtaDTO eta=nextEtaAt(id,lineId);if(eta!=null&&(best==null||eta.estimatedMinutes<best.estimatedMinutes))best=eta;}return best;}
    private EtaDTO nextEtaForBus(String busId,String lineId){EtaDTO best=null;for(String stationId:stationIdsArray(lineId)){List<EtaDTO> values=etaByStation.get(stationId);if(values!=null)for(EtaDTO eta:values)if(busId.equals(eta.busId)&&(best==null||eta.estimatedMinutes<best.estimatedMinutes))best=eta;}return best;}
    private EtaDTO nextEtaAt(String stationId,String lineId){List<EtaDTO> values=etaByStation.get(stationId);if(values==null)return null;EtaDTO best=null;for(EtaDTO eta:values)if((lineId==null||lineId.equals(eta.lineId))&&eta.status!=null&&eta.status.value()!=BusStatus._HORS_LIGNE&&(best==null||eta.estimatedMinutes<best.estimatedMinutes))best=eta;return best;}
    private String stationChain(LineDTO line){List<String> names=new ArrayList<String>();for(String id:stationIds(line))names.add(stationName(id));return names.isEmpty()?"Stations: —":"Stations: "+join(names," · ");}
    private String stationName(String id){StationDTO s=stationById.get(id);return s==null?"—":safe(s.name);}
    private String lineNameForBus(String busId){BusDTO bus=busById.get(busId);LineDTO line=bus==null?null:lineById.get(bus.lineId);return line==null?null:lineLabel(line);}
    private String lineLabel(LineDTO line){return line==null?"—":line.name==null||line.name.trim().isEmpty()?safe(line.id):safe(line.name);}
    private String friendlyAlert(AlertMessage alert,String line){String type=alert.getAlertType()==null?"":alert.getAlertType().toUpperCase(java.util.Locale.ROOT);String route="<b>"+html(line==null?"the network":line)+"</b>";if(type.contains("REPRISE")||type.contains("RESTOR"))return "<html>Service has been restored on "+route+".</html>";if(type.contains("DELAY")||type.contains("RETARD"))return "<html>Delays may affect "+route+".</html>";if(type.contains("SIGNAL_PERDU")||type.contains("HORS")||type.contains("OFFLINE"))return "<html>Service on "+route+" may be offline or limited.</html>";if(type.contains("BREAK")||type.contains("PANNE")||type.contains("DISRUPT"))return "<html>A service disruption may affect "+route+".</html>";return "<html>A service update is available for "+route+".</html>";}
    private String alertKind(AlertMessage a){String t=a.getAlertType()==null?"":a.getAlertType().toUpperCase(java.util.Locale.ROOT);if(t.contains("REPRISE")||t.contains("RESTOR"))return "Service restored";if(t.contains("DELAY")||t.contains("RETARD"))return "Delay";if(t.contains("SIGNAL_PERDU")||t.contains("HORS")||t.contains("OFFLINE"))return "Offline";return "Disruption";}
    private StatusBadge.Tone alertTone(AlertMessage a){String kind=alertKind(a);if("Service restored".equals(kind))return StatusBadge.Tone.ACTIVE;if("Delay".equals(kind))return StatusBadge.Tone.DELAYED;if("Offline".equals(kind))return StatusBadge.Tone.OFFLINE;return StatusBadge.Tone.BROKEN;}
    private StatusBadge passengerStatus(BusStatus status){if(status==null)return new StatusBadge("Unavailable",StatusBadge.Tone.OFFLINE);switch(status.value()){case BusStatus._EN_SERVICE:return new StatusBadge("In service",StatusBadge.Tone.ACTIVE);case BusStatus._EN_RETARD:return new StatusBadge("Delayed",StatusBadge.Tone.DELAYED);case BusStatus._EN_PANNE:return new StatusBadge("Breakdown",StatusBadge.Tone.BROKEN);default:return new StatusBadge("Out of service",StatusBadge.Tone.OFFLINE);}}
    private LineChip lineChip(LineDTO line){return new LineChip(lineLabel(line),lineNumber(line));}
    private int lineNumber(LineDTO line){String id=line==null?"":line.id;String digits=id.replaceAll("[^0-9]","");if(!digits.isEmpty())try{return Integer.parseInt(digits);}catch(NumberFormatException ignored){}int i=0;for(String key:lineById.keySet()){if(key.equals(id))return i+1;i++;}return 0;}
    private Color lineColor(LineDTO line){if(line==null)return CityMoveTokens.ACCENT;if("L1".equals(line.id))return CityMoveTokens.LINE_1;if("L2".equals(line.id))return CityMoveTokens.LINE_2;if("L3".equals(line.id))return CityMoveTokens.LINE_3;try{return Color.decode(line.colorHex);}catch(RuntimeException ex){return CityMoveTokens.ACCENT;}}
    private static String safe(String value){return value==null||value.trim().isEmpty()?"—":value;}
    private static String html(String value){return safe(value).replace("&","&amp;").replace("<","&lt;").replace(">","&gt;");}
    private static String formatCoordinate(double d){return Double.isFinite(d)?String.format(java.util.Locale.ROOT,"%.2f",d):"—";}
    private static String join(List<String> values,String delimiter){StringBuilder result=new StringBuilder();for(String value:values){if(result.length()>0)result.append(delimiter);result.append(value);}return result.toString();}

    private void setConnection(ConnectionBadge.State state,String text){headerRight.removeAll();if(lastEtaRefresh>0){JLabel updated=new JLabel("Updated "+plannedClock(lastEtaRefresh));updated.setForeground(CityMoveTokens.TEXT_SECONDARY);updated.setFont(CityMoveTokens.font(Font.PLAIN,11));updated.setBorder(BorderFactory.createEmptyBorder(0,0,0,12));headerRight.add(updated);}ConnectionBadge badge=new ConnectionBadge(state,text);headerRight.add(badge);headerRight.revalidate();headerRight.repaint();}
    private void updateConnectionBadge(){if(service!=null&&jmsConnected)setConnection(ConnectionBadge.State.CONNECTED,"Live data");else if(service!=null||jmsConnected)setConnection(ConnectionBadge.State.RECONNECTING,"Reconnecting...");else setConnection(ConnectionBadge.State.DISCONNECTED,"Not connected");}
    private void setMessage(String text){bannerHost.removeAll();errorBanner=null;if(text!=null&&!text.trim().isEmpty()){errorBanner=new InlineMessage(InlineMessage.Kind.ERROR,"Live data unavailable. Showing last known information. "+text);bannerHost.add(errorBanner,BorderLayout.CENTER);}bannerHost.revalidate();bannerHost.repaint();}
    private void showFailure(Throwable failure){Throwable cause=unwrap(failure);String text=message(cause);connectionFailed=true;liveStatus.setText("Network unavailable. "+text);setMessage(text);if(cause instanceof SystemException||service==null){service=null;CorbaSession lost=session;session=null;updateConnectionBadge();if(lost!=null)new SwingWorker<Void,Void>(){protected Void doInBackground(){lost.closeWithoutWaiting();return null;}}.execute();scheduleReconnect();}}
    private void scheduleReconnect(){if(closing)return;if(liveTimer!=null)liveTimer.stop();liveTimer=new Timer(10000,e->{if(service==null&&!closing)connect();});liveTimer.start();}
    private static Throwable unwrap(Throwable e){return e instanceof ExecutionException&&e.getCause()!=null?e.getCause():e;}
    private static String message(Throwable e){String value=e==null?null:e.getMessage();return value==null||value.trim().isEmpty()?"Network request failed.":value;}
    private void startAlertConsumer(){if(alertThread!=null)return;alertThread=new Thread(()->{long delay=500L;while(!closing){try{if(consumer==null){JmsAlertConsumer next=new JmsAlertConsumer();next.subscribe();if(closing){next.close();break;}consumer=next;jmsConnected=true;SwingUtilities.invokeLater(()->{liveStatus.setText("Public service alerts are live.");updateConnectionBadge();refreshAlerts();});}AlertMessage alert=consumer.receive(500L);delay=500L;if(alert!=null&&!closing)SwingUtilities.invokeLater(()->{for(int i=0;i<publicAlerts.size();i++)if(publicAlerts.get(i).getId().equals(alert.getId())){publicAlerts.remove(i);break;}publicAlerts.add(0,alert);while(publicAlerts.size()>50)publicAlerts.remove(publicAlerts.size()-1);refreshAlerts();});}catch(Exception ex){if(!closing){JmsAlertConsumer old=consumer;consumer=null;jmsConnected=false;if(old!=null)try{old.close();}catch(Exception ignored){}SwingUtilities.invokeLater(()->{liveStatus.setText("Public alerts are reconnecting...");updateConnectionBadge();refreshAlerts();});try{Thread.sleep(delay);}catch(InterruptedException stop){Thread.currentThread().interrupt();break;}delay=Math.min(30000L,delay*2L);}}}},"citymove-passenger-alerts");alertThread.setDaemon(true);alertThread.start();}
    private void closeResources(){if(closing)return;closing=true;if(liveTimer!=null)liveTimer.stop();if(connectionWorker!=null)connectionWorker.cancel(true);setEnabled(false);if(alertThread!=null)alertThread.interrupt();new SwingWorker<Void,Void>(){protected Void doInBackground(){JmsAlertConsumer current=consumer;if(current!=null)try{current.close();}catch(Exception ignored){}CorbaSession active=session;session=null;if(active!=null)active.closeWithoutWaiting();return null;}protected void done(){dispose();}}.execute();}
    private static final class LineColorIcon implements javax.swing.Icon{private final Color color;LineColorIcon(Color c){color=c;}public int getIconWidth(){return 18;}public int getIconHeight(){return 6;}public void paintIcon(java.awt.Component c,java.awt.Graphics g,int x,int y){g.setColor(color);g.fillRoundRect(x,y,18,6,6,6);}}
    private static final class LineSelectorButton extends JToggleButton{
        private static final long serialVersionUID=1L;
        LineSelectorButton(String text){super(text);setForeground(CityMoveTokens.NAVY);}
        @Override protected void paintComponent(java.awt.Graphics graphics){setForeground(isSelected()?Color.WHITE:CityMoveTokens.NAVY);java.awt.Graphics2D g=(java.awt.Graphics2D)graphics.create();g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(isSelected()?CityMoveTokens.NAVY:CityMoveTokens.SURFACE);g.fillRoundRect(0,0,getWidth()-1,getHeight()-1,getHeight(),getHeight());g.dispose();super.paintComponent(graphics);}
        @Override protected void paintBorder(java.awt.Graphics graphics){java.awt.Graphics2D g=(java.awt.Graphics2D)graphics.create();g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);g.setColor(isSelected()?CityMoveTokens.NAVY:CityMoveTokens.INPUT_BORDER);g.drawRoundRect(0,0,getWidth()-1,getHeight()-1,getHeight(),getHeight());g.dispose();}
    }
    private static final class StationMarker extends javax.swing.JComponent{private final Color color;StationMarker(Color c){color=c;setPreferredSize(new Dimension(14,38));setMinimumSize(getPreferredSize());setOpaque(false);}protected void paintComponent(java.awt.Graphics graphics){java.awt.Graphics2D g=(java.awt.Graphics2D)graphics.create();g.setColor(color);g.setStroke(new java.awt.BasicStroke(3));g.drawLine(7,0,7,getHeight());g.setColor(Color.WHITE);g.fillOval(1,13,12,12);g.setColor(color);g.drawOval(1,13,12,12);g.dispose();}}
    private static final class StationOption{final String id,name;StationOption(String id,String name){this.id=id;this.name=name;}public String toString(){return name;}}
    interface ConnectionLoader { NetworkSnapshot load() throws Exception; }
    static final class NetworkSnapshot{final CorbaSession session;final PassengerService service;final LineDTO[] lines;final List<StationDTO> stations;final List<BusDTO> buses;final Map<String,List<EtaDTO>> etas;final Map<String,List<ScheduledArrivalDTO>> scheduled;final boolean scheduleSupported;NetworkSnapshot(CorbaSession s,PassengerService p,LineDTO[] l,List<StationDTO> st,List<BusDTO> b,Map<String,List<EtaDTO>> e){this(s,p,l,st,b,e,Collections.<String,List<ScheduledArrivalDTO>>emptyMap(),false);}NetworkSnapshot(CorbaSession s,PassengerService p,LineDTO[] l,List<StationDTO> st,List<BusDTO> b,Map<String,List<EtaDTO>> e,Map<String,List<ScheduledArrivalDTO>> scheduled,boolean supported){session=s;service=p;lines=l==null?new LineDTO[0]:l;stations=st;buses=b;etas=e;this.scheduled=scheduled; scheduleSupported=supported;}}
    private static final class ArrivalBatch{final Map<String,List<EtaDTO>> etas;final Map<String,List<ScheduledArrivalDTO>> scheduled;final boolean scheduleSupported;ArrivalBatch(Map<String,List<EtaDTO>> e,Map<String,List<ScheduledArrivalDTO>> s,boolean supported){etas=e;scheduled=s;scheduleSupported=supported;}}
}
