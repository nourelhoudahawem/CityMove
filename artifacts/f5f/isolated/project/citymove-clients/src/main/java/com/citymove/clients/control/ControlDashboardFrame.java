package com.citymove.clients.control;

import com.citymove.clients.common.CorbaSession;
import com.citymove.clients.common.NetworkMapPanel;
import com.citymove.common.messaging.AlertMessage;
import com.citymove.common.messaging.JmsAlertConsumer;
import com.citymove.corba.*;
import com.citymove.ui.component.*;
import com.citymove.ui.component.table.BusIdCellRenderer;
import com.citymove.ui.component.table.LineChipCellRenderer;
import com.citymove.ui.component.table.StatusCellRenderer;
import com.citymove.ui.dialog.CityMoveDialog;
import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.navigation.*;
import com.citymove.ui.theme.CityMoveTokens;
import org.omg.CORBA.SystemException;

import javax.swing.*;
import javax.swing.event.ListSelectionEvent;
import javax.swing.table.AbstractTableModel;
import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Control Center shell. The existing schematic map and telemetry flow remain the live data sources. */
public final class ControlDashboardFrame extends JFrame {
    public static final String PAGE_MAP="map", PAGE_FLEET="fleet", PAGE_INCIDENTS="incidents", PAGE_LINES="lines";
    private final BusTableModel fleetModel=new BusTableModel();
    private final NetworkMapPanel map=new NetworkMapPanel();
    private final JTable overviewFleetTable=new DataTable(fleetModel,28);
    private final JTable fleetTable=new DataTable(fleetModel,28);
    private final JPanel pages=new JPanel(new CardLayout());
    private final JPanel mapLineLegend=new JPanel(new FlowLayout(FlowLayout.LEFT,12,0));
    private final JPanel linesRows=new ScrollableStack();
    private final JPanel linesStage=new JPanel(new CardLayout());
    private final NavigationController navigation=new NavigationController(pages,(CardLayout)pages.getLayout());
    private final JPanel messageHost=new JPanel(new BorderLayout());
    private final JLabel corbaService=new JLabel("Disconnected"), jmsService=new JLabel("Connecting…");
    private final StatusDot corbaDot=new StatusDot(), jmsDot=new StatusDot();
    private final JPanel sidebarFooter=new JPanel();
    private final List<IncidentListView> incidentViews=new ArrayList<IncidentListView>();
    private final Map<String,AlertRecord> alertRecords=new LinkedHashMap<String,AlertRecord>();
    private final Map<String,String> incidentErrors=new HashMap<String,String>();
    private final StatCard totalStat=new StatCard("Total fleet","—");
    private final StatCard activeStat=new StatCard("Active","—",CityMoveTokens.ACTIVE);
    private final StatCard delayedStat=new StatCard("Delayed","—",CityMoveTokens.DELAYED);
    private final StatCard brokenStat=new StatCard("Broken down","—",CityMoveTokens.BROKEN);
    private final StatCard offlineStat=new StatCard("Offline","—",CityMoveTokens.OFFLINE);
    private final JPanel selectedBusContent=new JPanel(new BorderLayout());
    private final JPanel selectedBusStatusSlot=new JPanel(new FlowLayout(FlowLayout.RIGHT,0,0));
    private final AtomicBoolean polling=new AtomicBoolean();
    private CorbaSession session;
    private ControlService control;
    private AdminService admin;
    private PassengerService passenger;
    private LineDTO[] lines=new LineDTO[0];
    private StationDTO[] stations=new StationDTO[0];
    private IncidentDTO[] incidents=new IncidentDTO[0];
    private boolean dataLoaded, corbaConnected, jmsConnected, busy;
    private volatile boolean closing;
    private String selectedPage=PAGE_MAP;
    private String selectedBusId;
    private String lastError;
    private javax.swing.Timer fleetTimer;
    private volatile JmsAlertConsumer alertConsumer;
    private Thread alertThread;
    private DashboardShell shell;
    private JPanel shellCenter;
    private AppHeader currentHeader;
    private AppSidebar sidebar;
    private String sidebarIncidentCount;

    public ControlDashboardFrame(){
        super("CityMove | Control Center");
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setMinimumSize(new Dimension(1080,700));setSize(1440,900);setLocationRelativeTo(null);
        configureFleetTables();buildPages();buildShell();
        map.setOnBusSelected(bus->{if(bus==null){selectedBusId=null;showSelectedBus(null);}else selectBus(bus.id,true);});
        map.setOnStationSelected(station->{});
        map.setOnLineFilterChanged(id->{});
        addWindowListener(new WindowAdapter(){@Override public void windowClosing(WindowEvent event){closeResources();}});
        startAlertConsumer();
    }

    /** Exposed for the Control Center navigation smoke test. */
    public String getCurrentPageId(){return navigation.getSelectedId();}

    public void connect(){if(busy||closing)return;run(new Callable<Snapshot>(){public Snapshot call()throws Exception{
        CorbaSession opened=CorbaSession.connectDefault();try{ControlService c=opened.controlService();AdminService a=opened.adminService();PassengerService p=opened.passengerService();
            BusDTO[] fleet=c.getFleetSnapshot();LineDTO[] routes=a.listAllLines();StationDTO[] stops=a.listAllStations();
            return new Snapshot(opened,c,a,p,fleet,c.getRecentIncidents(),c.getRecentAlerts(),routes,stops,loadEtas(p,fleet));
        }catch(Exception failure){opened.close();throw failure;}}
    },new Success<Snapshot>(){public void accept(Snapshot snapshot){session=snapshot.session;control=snapshot.control;admin=snapshot.admin;passenger=snapshot.passenger;applySnapshot(snapshot);startFleetPolling();setCorbaState(true);setMessage(null);}});}

    private void configureFleetTables(){configureFleetTable(overviewFleetTable,true);configureFleetTable(fleetTable,false);}
    private void configureFleetTable(JTable table,boolean compact){
        table.getColumnModel().getColumn(0).setCellRenderer(new BusIdCellRenderer());
        table.getColumnModel().getColumn(1).setCellRenderer(new LineChipCellRenderer(value->{String id=(String)value;if(id==null||id.trim().isEmpty())return null;return new LineChip("Line "+lineNumber(id),lineNumber(id));}));
        table.getColumnModel().getColumn(2).setCellRenderer(new StatusCellRenderer(this::statusBadge));
        table.getColumnModel().getColumn(0).setMinWidth(compact?72:84);
        table.getColumnModel().getColumn(0).setPreferredWidth(compact?78:90);
        table.getColumnModel().getColumn(1).setMinWidth(compact?72:80);
        table.getColumnModel().getColumn(1).setPreferredWidth(compact?76:84);
        table.getColumnModel().getColumn(2).setMinWidth(compact?112:130);
        table.getColumnModel().getColumn(2).setPreferredWidth(compact?122:150);
        table.getColumnModel().getColumn(3).setMinWidth(compact?66:88);
        table.getColumnModel().getColumn(3).setPreferredWidth(compact?72:100);
        table.getColumnModel().getColumn(4).setMinWidth(compact?110:180);
        table.getColumnModel().getColumn(4).setPreferredWidth(compact?136:220);
        table.getColumnModel().getColumn(5).setMinWidth(compact?54:72);
        table.getColumnModel().getColumn(5).setPreferredWidth(compact?60:90);
        if(compact)table.setPreferredScrollableViewportSize(new Dimension(480,104));
        table.getSelectionModel().addListSelectionListener((ListSelectionEvent e)->{if(!e.getValueIsAdjusting()&&table.getSelectedRow()>=0){BusDTO bus=fleetModel.getBusAt(table.convertRowIndexToModel(table.getSelectedRow()));selectBus(bus.id,true);}});
        table.addMouseListener(new MouseAdapter(){@Override public void mouseClicked(MouseEvent event){if(event.getClickCount()==2&&table.getSelectedRow()>=0)editBusStatus(fleetModel.getBusAt(table.convertRowIndexToModel(table.getSelectedRow())));}});
    }

    private JPanel buildOverview(){
        JPanel root=new JPanel(new BorderLayout(0,14));root.setOpaque(false);
        JPanel stats=new JPanel(new GridLayout(1,5,16,0));stats.setOpaque(false);stats.add(totalStat);stats.add(activeStat);stats.add(delayedStat);stats.add(brokenStat);stats.add(offlineStat);root.add(stats,BorderLayout.NORTH);
        JPanel columns=new JPanel(new GridBagLayout());columns.setOpaque(false);
        GridBagConstraints c=new GridBagConstraints();c.fill=GridBagConstraints.BOTH;c.insets=new Insets(0,0,0,16);c.weightx=1;c.weighty=1;c.gridx=0;c.gridy=0;
        columns.add(buildOverviewLeft(),c);
        c.gridx=1;c.weightx=0;c.insets=new Insets(0,0,0,0);
        columns.add(buildOverviewRight(),c);
        root.add(columns,BorderLayout.CENTER);return root;
    }
    private JPanel buildOverviewLeft(){
        JPanel p=new JPanel(new GridBagLayout());p.setOpaque(false);p.setMinimumSize(new Dimension(440,360));
        GridBagConstraints c=new GridBagConstraints();c.gridx=0;c.fill=GridBagConstraints.BOTH;c.weightx=1;c.insets=new Insets(0,0,14,0);
        Card mapCard=new Card(new BorderLayout(0,8));mapCard.setMinimumSize(new Dimension(420,270));mapCard.add(mapLineLegend,BorderLayout.NORTH);populateLineLegend();mapCard.add(map,BorderLayout.CENTER);
        c.gridy=0;c.weighty=0.70;p.add(mapCard,c);
        Card fleetCard=new Card(new BorderLayout(0,8));fleetCard.add(cardHeading("Fleet overview","Positions validated by server",null),BorderLayout.NORTH);fleetCard.add(emptyTable(overviewFleetTable,"No buses registered."),BorderLayout.CENTER);fleetCard.setMinimumSize(new Dimension(420,130));
        c.gridy=1;c.weighty=0.30;c.insets=new Insets(0,0,0,0);p.add(fleetCard,c);return p;
    }
    private JPanel buildOverviewRight(){
        JPanel p=new JPanel(new GridBagLayout());p.setOpaque(false);
        p.setPreferredSize(new Dimension(352,0));p.setMinimumSize(new Dimension(332,0));p.setMaximumSize(new Dimension(352,Integer.MAX_VALUE));
        GridBagConstraints c=new GridBagConstraints();c.gridx=0;c.fill=GridBagConstraints.BOTH;c.weightx=1;c.insets=new Insets(0,0,14,0);
        c.gridy=0;c.weighty=0.34;p.add(selectedBusCard(),c);
        c.gridy=1;c.weighty=0.66;c.insets=new Insets(0,0,0,0);p.add(buildIncidentCard(),c);return p;
    }
    private JPanel selectedBusCard(){
        Card card=new Card(new BorderLayout(0,12));
        selectedBusStatusSlot.setOpaque(false);
        selectedBusStatusSlot.setLayout(new GridBagLayout());
        card.add(cardHeading("Selected bus",null,selectedBusStatusSlot),BorderLayout.NORTH);
        selectedBusContent.setOpaque(false);
        selectedBusContent.add(new EmptyState("Select a bus on the map or in the fleet table.",null),BorderLayout.CENTER);
        card.add(selectedBusContent,BorderLayout.CENTER);
        card.setMinimumSize(new Dimension(320,176));
        return card;
    }
    private JPanel buildFleetPage(){Card card=new Card(new BorderLayout(0,12));card.add(cardHeading("Fleet","Double-click a row to update its status",null),BorderLayout.NORTH);card.add(emptyTable(fleetTable,"No buses registered."),BorderLayout.CENTER);JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);p.add(card);return p;}
    private JPanel buildLinesPage(){
        Card card=new Card(new BorderLayout(0,12));
        card.add(cardHeading("Lines","Route order and assigned fleet",null),BorderLayout.NORTH);
        JScrollPane scroll=new JScrollPane(linesRows,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(BorderFactory.createEmptyBorder());scroll.setOpaque(false);scroll.getViewport().setOpaque(false);
        linesStage.setOpaque(false);
        linesStage.add(scroll,"rows");
        linesStage.add(new EmptyState("No lines registered.",null),"empty");
        linesStage.add(new EmptyState("Loading...",null),"loading");
        refreshLinesView();
        card.add(linesStage,BorderLayout.CENTER);
        JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);p.add(card);return p;
    }
    private JPanel buildIncidentPage(){Card card=new Card(new BorderLayout(0,12));card.add(cardHeading("Incidents","Live alerts via JMS · incident records via CORBA",null),BorderLayout.NORTH);IncidentListView view=new IncidentListView(false);incidentViews.add(view);card.add(view,BorderLayout.CENTER);JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);p.add(card);return p;}
    private JPanel buildIncidentCard(){Card card=new Card(new BorderLayout(0,10));card.add(cardHeading("Alerts & incidents","via JMS",null),BorderLayout.NORTH);IncidentListView view=new IncidentListView(true);incidentViews.add(view);card.add(view,BorderLayout.CENTER);card.setMinimumSize(new Dimension(320,220));return card;}
    private void buildPages(){navigation.addPage(PAGE_MAP,buildOverview());navigation.addPage(PAGE_FLEET,buildFleetPage());navigation.addPage(PAGE_INCIDENTS,buildIncidentPage());navigation.addPage(PAGE_LINES,buildLinesPage());}
    private JPanel cardHeading(String title,String hint,JComponent action){
        JPanel panel=new JPanel(new BorderLayout(8,0));panel.setOpaque(false);
        JLabel label=new JLabel(title.toUpperCase(Locale.ROOT));label.setForeground(CityMoveTokens.TEXT_SECONDARY);label.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.CARD_LABEL));
        panel.add(label,BorderLayout.WEST);
        if(hint!=null&&action==null){
            JLabel h=new JLabel(hint);h.setForeground(CityMoveTokens.TEXT_SECONDARY);h.setFont(CityMoveTokens.font(Font.PLAIN,12));h.setHorizontalAlignment(SwingConstants.RIGHT);
            panel.add(h,BorderLayout.EAST);
        }else if(hint!=null){
            JLabel h=new JLabel(hint);h.setForeground(CityMoveTokens.TEXT_SECONDARY);h.setFont(CityMoveTokens.font(Font.PLAIN,12));
            panel.add(h,BorderLayout.CENTER);
        }
        if(action!=null)panel.add(action,BorderLayout.EAST);
        return panel;
    }
    private void populateLineLegend(){
        mapLineLegend.removeAll();mapLineLegend.setOpaque(false);
        if(lines.length==0){
            JLabel none=new JLabel(dataLoaded?"No lines available.":"Loading network lines…");
            none.setForeground(CityMoveTokens.TEXT_SECONDARY);none.setFont(CityMoveTokens.font(Font.PLAIN,12));
            mapLineLegend.add(none);
        }else{
            for(int i=0;i<lines.length;i++){
                LineDTO line=lines[i];
                JPanel item=new JPanel(new FlowLayout(FlowLayout.LEFT,6,0));item.setOpaque(false);
                final Color lineCol=lineTokenColor(line,i);
                JPanel swatch=new JPanel(){
                    @Override protected void paintComponent(Graphics graphics){
                        super.paintComponent(graphics);
                        Graphics2D g=(Graphics2D)graphics.create();
                        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                        g.setColor(lineCol);g.fillRoundRect(0,(getHeight()-4)/2,18,4,4,4);g.dispose();
                    }
                };
                swatch.setOpaque(false);swatch.setPreferredSize(new Dimension(18,12));
                JLabel label=new JLabel(line.name==null?line.id:line.name);
                label.setForeground(CityMoveTokens.TEXT_BODY_2);label.setFont(CityMoveTokens.font(Font.PLAIN,12));
                item.add(swatch);item.add(label);mapLineLegend.add(item);
            }
        }
        mapLineLegend.revalidate();mapLineLegend.repaint();
    }

    private void buildShell(){
        JPanel content=new JPanel(new BorderLayout(0,12));content.setBackground(CityMoveTokens.PAGE);messageHost.setOpaque(false);messageHost.setVisible(false);content.add(messageHost,BorderLayout.NORTH);content.add(pages,BorderLayout.CENTER);
        sidebarFooter.setOpaque(false);sidebarFooter.setLayout(new BoxLayout(sidebarFooter,BoxLayout.Y_AXIS));JLabel services=new JLabel("SERVICES");services.setForeground(CityMoveTokens.NAV_MUTED);services.setFont(CityMoveTokens.font(Font.BOLD,11));sidebarFooter.add(services);sidebarFooter.add(Box.createVerticalStrut(8));sidebarFooter.add(serviceRow("CORBA server",corbaDot,corbaService));sidebarFooter.add(Box.createVerticalStrut(6));sidebarFooter.add(serviceRow("JMS broker",jmsDot,jmsService));
        sidebar=makeSidebar();currentHeader=createHeader();shell=new DashboardShell(sidebar,currentHeader,content);shellCenter=(JPanel)((BorderLayout)shell.getLayout()).getLayoutComponent(BorderLayout.CENTER);setContentPane(shell);updateConnectionUI();
    }
    private AppSidebar makeSidebar(){List<NavItem> items=Arrays.asList(new NavItem(PAGE_MAP,"Network Map",CityMoveIcons.Name.OVERVIEW),new NavItem(PAGE_FLEET,"Fleet",CityMoveIcons.Name.BUS),new NavItem(PAGE_INCIDENTS,"Incidents",CityMoveIcons.Name.ALERT,sidebarIncidentCount),new NavItem(PAGE_LINES,"Lines",CityMoveIcons.Name.ROUTE));return new AppSidebar("CityMove","Control Center",items,selectedPage,id->{selectedPage=id;navigation.show(id);sidebar.setActive(id);updateHeader();});}
    private JPanel serviceRow(String label,StatusDot dot,JLabel state){JPanel row=new JPanel(new BorderLayout(8,0));row.setOpaque(false);row.setMaximumSize(new Dimension(Integer.MAX_VALUE,20));row.add(dot,BorderLayout.WEST);JLabel name=new JLabel(label);name.setForeground(CityMoveTokens.NAV_BODY);name.setFont(CityMoveTokens.font(Font.PLAIN,12));row.add(name,BorderLayout.CENTER);state.setForeground(CityMoveTokens.NAV_BODY);state.setFont(CityMoveTokens.font(Font.PLAIN,12));row.add(state,BorderLayout.EAST);return row;}
    private AppHeader createHeader(){
        String title=PAGE_FLEET.equals(selectedPage)?"Fleet":PAGE_INCIDENTS.equals(selectedPage)?"Incidents":PAGE_LINES.equals(selectedPage)?"Lines":"Network Map";
        String subtitle=dataLoaded?lines.length+" lines · "+fleetModel.getRowCount()+" buses":"Network lines and buses · loading";
        JPanel right=new JPanel(new FlowLayout(FlowLayout.RIGHT,12,0));JButton refresh=CityMoveButtons.secondary("Refresh");refresh.addActionListener(e->refresh());right.add(refresh);ConnectionBadge.State state=corbaConnected?ConnectionBadge.State.CONNECTED:ConnectionBadge.State.DISCONNECTED;right.add(new ConnectionBadge(state,corbaConnected?"Server connected":"Server disconnected"));CountButton bell=new CountButton(openIncidentCount());bell.addActionListener(e->{selectedPage=PAGE_INCIDENTS;navigation.show(PAGE_INCIDENTS);sidebar.setActive(PAGE_INCIDENTS);updateHeader();});right.add(bell);
        return new AppHeader(title,subtitle,right);
    }
    private void updateHeader(){if(currentHeader==null||shellCenter==null)return;AppHeader replacement=createHeader();shellCenter.remove(currentHeader);currentHeader=replacement;shellCenter.add(currentHeader,BorderLayout.NORTH);shellCenter.revalidate();shellCenter.repaint();}
    private void updateConnectionUI(){corbaDot.setColor(corbaConnected?CityMoveTokens.ACTIVE:CityMoveTokens.BROKEN);jmsDot.setColor(jmsConnected?CityMoveTokens.ACTIVE:(closing?CityMoveTokens.OFFLINE:CityMoveTokens.DELAYED));corbaService.setText(corbaConnected?"Connected":"Disconnected");jmsService.setText(jmsConnected?"Connected":(closing?"Stopped":"Retrying"));updateHeader();sidebarFooter.repaint();}
    private void updateSidebarCount(){int open=openIncidentCount();String count=open>0?String.valueOf(open):null;if(Objects.equals(count,sidebarIncidentCount))return;sidebarIncidentCount=count;if(shell!=null){shell.remove(sidebar);sidebar=makeSidebar();shell.add(sidebar,BorderLayout.WEST);shell.revalidate();shell.repaint();}}

    private void setMessage(String text){lastError=text;messageHost.removeAll();if(text!=null&&!text.trim().isEmpty()){messageHost.add(new InlineMessage(InlineMessage.Kind.ERROR,text),BorderLayout.CENTER);messageHost.setVisible(true);}else messageHost.setVisible(false);messageHost.revalidate();messageHost.repaint();}
    private void showOperationMessage(String message){messageHost.removeAll();messageHost.add(new InlineMessage(InlineMessage.Kind.INFO,message),BorderLayout.CENTER);messageHost.setVisible(true);messageHost.revalidate();messageHost.repaint();}
    private void setCorbaState(boolean connected){if(corbaConnected==connected)return;corbaConnected=connected;updateConnectionUI();setManagementEnabled(connected);}

    private void startFleetPolling(){if(fleetTimer!=null)fleetTimer.stop();fleetTimer=new javax.swing.Timer(1200,e->{final ControlService current=control;final PassengerService etaService=passenger;if(current==null||closing||busy||!polling.compareAndSet(false,true))return;new SwingWorker<FleetSnapshot,Void>(){
        protected FleetSnapshot doInBackground()throws Exception{BusDTO[] data=current.getFleetSnapshot();return new FleetSnapshot(data,loadEtas(etaService,data));}
        protected void done(){polling.set(false);if(closing||control!=current)return;try{FleetSnapshot data=get();fleetModel.set(data.buses,data.etas,stations);refreshLinesView();updateMap(data.buses);updateStats();updateHeader();if(selectedBusId!=null)showSelectedBus(findBus(selectedBusId));setCorbaState(true);}catch(Exception failure){handleFailure(failure);}}
    }.execute();});fleetTimer.start();}
    private void refresh(){if(control==null){connect();return;}if(busy||closing)return;final ControlService current=control;final AdminService currentAdmin=admin;final PassengerService currentPassenger=passenger;run(new Callable<Snapshot>(){public Snapshot call()throws Exception{BusDTO[] fleet=current.getFleetSnapshot();LineDTO[] routes=currentAdmin.listAllLines();StationDTO[] stops=currentAdmin.listAllStations();return new Snapshot(null,current,currentAdmin,currentPassenger,fleet,current.getRecentIncidents(),current.getRecentAlerts(),routes,stops,loadEtas(currentPassenger,fleet));}},new Success<Snapshot>(){public void accept(Snapshot snapshot){applySnapshot(snapshot);setCorbaState(true);setMessage(null);}});}
    private void applySnapshot(Snapshot snapshot){dataLoaded=true;lines=snapshot.lines==null?new LineDTO[0]:snapshot.lines;stations=snapshot.stations==null?new StationDTO[0]:snapshot.stations;incidents=snapshot.incidents==null?new IncidentDTO[0]:snapshot.incidents;fleetModel.set(snapshot.fleet,snapshot.etas,stations);refreshLinesView();populateLineLegend();mergeAlerts(snapshot.alerts);updateMap(snapshot.fleet);updateStats();refreshIncidentViews();updateSidebarCount();updateHeader();}
    private Map<String,EtaDTO> loadEtas(PassengerService service,BusDTO[] fleet){Map<String,EtaDTO> result=new HashMap<String,EtaDTO>();if(service==null||fleet==null)return result;Set<String> targets=new LinkedHashSet<String>();for(BusDTO bus:fleet)if(bus!=null&&bus.targetStationId!=null&&!bus.targetStationId.trim().isEmpty())targets.add(bus.targetStationId);for(String stationId:targets){try{EtaDTO[] values=service.getEstimatedArrivals(stationId);if(values!=null)for(EtaDTO eta:values)if(eta!=null&&eta.busId!=null&&eta.stationId!=null&&stationId.equals(eta.stationId))result.put(eta.busId,eta);}catch(Exception unavailable){/* Missing ETA is shown as a dash; fleet data remains usable. */}}return result;}
    private void mergeAlerts(AlertDTO[] serverAlerts){for(Iterator<Map.Entry<String,AlertRecord>> it=alertRecords.entrySet().iterator();it.hasNext();)if(it.next().getValue().serverRecord)it.remove();if(serverAlerts!=null)for(AlertDTO alert:serverAlerts)if(alert!=null&&alert.id!=null)alertRecords.put(alert.id,AlertRecord.from(alert,resolveLineForBus(alert.busId)));refreshIncidentViews();updateSidebarCount();updateHeader();}
    private String resolveLineForBus(String busId){BusDTO bus=findBus(busId);return bus!=null&&bus.lineId!=null&&!bus.lineId.trim().isEmpty()?bus.lineId:null;}
    private void updateMap(BusDTO[] fleet){map.setNetwork(lines,stations,fleet);if(selectedBusId!=null)map.selectBus(selectedBusId,false);}
    private void updateStats(){if(!dataLoaded){return;}int active=0,delayed=0,broken=0,offline=0;for(BusDTO bus:fleetModel.getBuses()){if(bus.status==BusStatus.EN_SERVICE)active++;else if(bus.status==BusStatus.EN_RETARD)delayed++;else if(bus.status==BusStatus.EN_PANNE)broken++;else offline++;}totalStat.setValue(String.valueOf(fleetModel.getRowCount()));activeStat.setValue(String.valueOf(active));delayedStat.setValue(String.valueOf(delayed));brokenStat.setValue(String.valueOf(broken));offlineStat.setValue(String.valueOf(offline));activeStat.getValueLabel().setForeground(CityMoveTokens.ACTIVE_TEXT);delayedStat.getValueLabel().setForeground(CityMoveTokens.DELAYED_STAT);brokenStat.getValueLabel().setForeground(CityMoveTokens.BROKEN_TEXT);offlineStat.getValueLabel().setForeground(CityMoveTokens.OFFLINE_TEXT);}
    private void selectBus(String busId,boolean syncTable){selectedBusId=busId;if(busId!=null){map.selectBus(busId,false);if(syncTable){selectTableRow(overviewFleetTable,busId);selectTableRow(fleetTable,busId);}}showSelectedBus(findBus(busId));}
    private void selectTableRow(JTable table,String busId){for(int row=0;row<fleetModel.getRowCount();row++)if(busId.equals(fleetModel.getBusAt(row).id)){int view=table.convertRowIndexToView(row);table.getSelectionModel().setSelectionInterval(view,view);return;}}
    private BusDTO findBus(String id){if(id==null)return null;for(BusDTO bus:fleetModel.getBuses())if(id.equals(bus.id))return bus;return null;}
    private void showSelectedBus(BusDTO bus){
        selectedBusContent.removeAll();
        selectedBusStatusSlot.removeAll();
        if(bus==null){
            selectedBusContent.add(new EmptyState("Select a bus on the map or in the fleet table.",null),BorderLayout.CENTER);
        }else{
            StatusBadge selectedStatus=statusBadge(bus.status);selectedStatus.setAlignmentY(Component.CENTER_ALIGNMENT);
            GridBagConstraints statusConstraints=new GridBagConstraints();statusConstraints.gridx=0;statusConstraints.gridy=0;statusConstraints.weightx=1;statusConstraints.anchor=GridBagConstraints.LINE_END;
            selectedBusStatusSlot.add(selectedStatus,statusConstraints);
            JPanel details=new JPanel(new BorderLayout(0,12));details.setOpaque(false);
            JPanel identity=new JPanel(new FlowLayout(FlowLayout.LEFT,10,0));identity.setOpaque(false);identity.setMaximumSize(new Dimension(Integer.MAX_VALUE,24));
            JLabel id=new JLabel(bus.id);id.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.SELECTED_BUS));id.setForeground(CityMoveTokens.NAVY);
            identity.add(id);
            String lineText=bus.lineId==null||bus.lineId.trim().isEmpty()?null:"Line "+lineNumber(bus.lineId);
            if(lineText!=null)identity.add(new LineChip(lineText,lineNumber(bus.lineId)));
            details.add(identity,BorderLayout.NORTH);
            JPanel values=new JPanel(new GridLayout(2,2,14,12));values.setOpaque(false);
            values.add(keyValue("Position",validPosition(bus)?String.format(Locale.ROOT,"(%.1f, %.1f)",bus.x,bus.y):"—"));
            values.add(keyValue("Speed (km/h)",validPosition(bus)&&Double.isFinite(bus.speedKmh)?String.format(Locale.ROOT,"%.0f",bus.speedKmh):"—"));
            values.add(keyValue("Next station",stationName(bus.targetStationId)));
            values.add(keyValue("ETA",fleetModel.getEta(bus.id)));
            details.add(values,BorderLayout.CENTER);
            selectedBusContent.add(details,BorderLayout.CENTER);
        }
        selectedBusStatusSlot.revalidate();selectedBusStatusSlot.repaint();
        selectedBusContent.revalidate();selectedBusContent.repaint();
    }
    private JPanel keyValue(String label,String value){JPanel p=new JPanel(new BorderLayout(0,4));p.setOpaque(false);JLabel k=new JLabel(label);k.setForeground(CityMoveTokens.TEXT_SECONDARY);k.setFont(CityMoveTokens.font(Font.PLAIN,12));JLabel v=new JLabel(value==null?"—":value);v.setForeground("ETA".equals(label)?CityMoveTokens.ACCENT:CityMoveTokens.NAVY);v.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.KEY_VALUE));p.add(k,BorderLayout.NORTH);p.add(v,BorderLayout.CENTER);return p;}
    private boolean validPosition(BusDTO bus){return bus!=null&&Double.isFinite(bus.x)&&Double.isFinite(bus.y);}
    private String stationName(String id){if(id==null||id.trim().isEmpty())return "—";for(StationDTO station:stations)if(id.equals(station.id))return station.name==null||station.name.trim().isEmpty()?"—":station.name;return id;}

    private void refreshLinesView(){
        linesRows.removeAll();
        CardLayout layout=(CardLayout)linesStage.getLayout();
        if(!dataLoaded){layout.show(linesStage,"loading");return;}
        if(lines.length==0){layout.show(linesStage,"empty");return;}
        for(int i=0;i<lines.length;i++){
            final LineDTO line=lines[i];
            final Color color=lineTokenColor(line,i);
            JPanel row=new JPanel(new BorderLayout(14,0));row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(i==0?0:1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(12,16,12,16)));
            JComponent bar=new JComponent(){
                @Override public Dimension getPreferredSize(){return new Dimension(6,38);}
                @Override protected void paintComponent(Graphics graphics){
                    Graphics2D g=(Graphics2D)graphics.create();g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
                    g.setColor(color);g.fillRoundRect(0,0,getWidth(),getHeight(),6,6);g.dispose();
                }
            };
            row.add(bar,BorderLayout.WEST);

            JPanel center=new JPanel(new BorderLayout(0,4));center.setOpaque(false);
            JPanel top=new JPanel(new BorderLayout(8,0));top.setOpaque(false);
            JPanel titleGroup=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));titleGroup.setOpaque(false);
            JLabel name=new JLabel(line.name==null||line.name.trim().isEmpty()?line.id:line.name);
            name.setFont(CityMoveTokens.font(Font.BOLD,14));name.setForeground(CityMoveTokens.NAVY);
            int stationCount=line.stationIds==null?0:line.stationIds.length;
            List<String> lineBuses=busesForLine(line.id);
            JLabel details=new JLabel(stationCount+" stations · "+lineBuses.size()+" buses");
            details.setFont(CityMoveTokens.font(Font.PLAIN,13));details.setForeground(CityMoveTokens.TEXT_SECONDARY);
            titleGroup.add(name);titleGroup.add(details);
            top.add(titleGroup,BorderLayout.WEST);

            JPanel rightChips=new JPanel(new FlowLayout(FlowLayout.RIGHT,6,0));rightChips.setOpaque(false);
            rightChips.add(new LineChip("Line "+lineNumber(line.id),lineNumber(line.id)));
            if(!lineBuses.isEmpty()){
                JLabel busList=new JLabel(String.join(", ",lineBuses));
                busList.setFont(CityMoveTokens.font(Font.BOLD,12));busList.setForeground(CityMoveTokens.TEXT_BODY_2);
                rightChips.add(busList);
            }
            top.add(rightChips,BorderLayout.EAST);
            center.add(top,BorderLayout.NORTH);

            JLabel chain=new JLabel(stationChain(line));
            chain.setFont(CityMoveTokens.font(Font.PLAIN,12));chain.setForeground(CityMoveTokens.TEXT_SECONDARY);
            center.add(chain,BorderLayout.SOUTH);

            row.add(center,BorderLayout.CENTER);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE,row.getPreferredSize().height));
            linesRows.add(row);
        }
        layout.show(linesStage,"rows");
        linesRows.revalidate();linesRows.repaint();
    }

    private String stationChain(LineDTO line){
        if(line.stationIds==null||line.stationIds.length==0)return "—";
        StringBuilder out=new StringBuilder();
        for(String id:line.stationIds){if(out.length()>0)out.append("  ·  ");out.append(stationName(id));}
        return out.toString();
    }

    private List<String> busesForLine(String lineId){
        List<String> ids=new ArrayList<String>();
        for(BusDTO bus:fleetModel.getBuses())if(lineId!=null&&lineId.equals(bus.lineId))ids.add(bus.id);
        return ids;
    }

    private static Color lineTokenColor(LineDTO line,int index){
        if(line!=null&&line.id!=null){
            if("L1".equals(line.id))return CityMoveTokens.LINE_1;
            if("L2".equals(line.id))return CityMoveTokens.LINE_2;
            if("L3".equals(line.id))return CityMoveTokens.LINE_3;
        }
        Color[] fallback={CityMoveTokens.LINE_1,CityMoveTokens.LINE_2,CityMoveTokens.LINE_3};
        if(line!=null&&line.colorHex!=null){
            try{return Color.decode(line.colorHex);}catch(RuntimeException ignored){}
        }
        return fallback[Math.max(0,index)%fallback.length];
    }

    private JPanel emptyTable(JTable table,String text){JPanel p=new JPanel(new CardLayout());CardLayout layout=(CardLayout)p.getLayout();JScrollPane scroll=new JScrollPane(table);scroll.setBorder(BorderFactory.createEmptyBorder());p.add(scroll,"table");p.add(new EmptyState(text,null),"empty");p.add(new EmptyState("Loading...",null),"loading");Runnable update=()->layout.show(p,table.getModel().getRowCount()>0?"table":dataLoaded?"empty":"loading");table.getModel().addTableModelListener(e->update.run());update.run();return p;}
    private StatusBadge statusBadge(Object value){BusStatus status=value instanceof BusStatus?(BusStatus)value:null;if(status==BusStatus.EN_SERVICE)return new StatusBadge("Active",StatusBadge.Tone.ACTIVE);if(status==BusStatus.EN_RETARD)return new StatusBadge("Delayed",StatusBadge.Tone.DELAYED);if(status==BusStatus.EN_PANNE)return new StatusBadge("Broken down",StatusBadge.Tone.BROKEN);return new StatusBadge(status==null?"—":"Offline",StatusBadge.Tone.OFFLINE);}
    private StatusBadge statusBadge(BusStatus status){return statusBadge((Object)status);}
    private int lineNumber(String id){if(id==null)return 0;for(int i=id.length()-1;i>=0;i--)if(!Character.isDigit(id.charAt(i))){if(i+1<id.length())try{return Integer.parseInt(id.substring(i+1));}catch(NumberFormatException ignored){}break;}return 0;}
    private void setManagementEnabled(boolean enabled){for(IncidentListView view:incidentViews)view.setActionsEnabled(enabled);overviewFleetTable.repaint();fleetTable.repaint();}

    private void refreshIncidentViews(){for(IncidentListView view:incidentViews)view.refresh();}
    private int openIncidentCount(){int count=0;for(IncidentDTO incident:incidents)if(incident!=null&&!incident.resolved)count++;return count;}
    private List<IncidentEntry> entries(String tab){List<IncidentEntry> result=new ArrayList<IncidentEntry>();if("open".equals(tab)){for(IncidentDTO i:incidents)if(i!=null&&!i.resolved)result.add(IncidentEntry.incident(i));for(AlertRecord a:alertRecords.values())if(!a.acknowledged)result.add(IncidentEntry.alert(a));}else if("acknowledged".equals(tab)){for(AlertRecord a:alertRecords.values())if(a.acknowledged)result.add(IncidentEntry.alert(a));}else{for(IncidentDTO i:incidents)if(i!=null&&i.resolved)result.add(IncidentEntry.incident(i));}Collections.sort(result,(a,b)->Long.compare(b.timestamp,a.timestamp));return result;}
    private String key(IncidentEntry entry){return (entry.alert?"alert:":"incident:")+entry.id;}
    private String relativeTime(long timestamp){long seconds=Math.max(0L,(System.currentTimeMillis()-timestamp)/1000L);if(seconds<60)return seconds+"s ago";if(seconds<3600)return (seconds/60)+"m ago";if(seconds<86400)return (seconds/3600)+"h ago";return (seconds/86400)+"d ago";}
    static StatusBadge alertBadge(String type){String value=type==null?"":type.toUpperCase(Locale.ROOT);if("REPRISE_SERVICE".equals(value))return new StatusBadge("Service restored",StatusBadge.Tone.ACTIVE);if(value.contains("RETARD")||value.contains("DELAY"))return new StatusBadge("Delay",StatusBadge.Tone.DELAYED);if(value.contains("SIGNAL_PERDU")||value.contains("HORS")||value.contains("OFFLINE"))return new StatusBadge("Offline",StatusBadge.Tone.OFFLINE);return new StatusBadge("Breakdown",StatusBadge.Tone.BROKEN);}

    private void editBusStatus(BusDTO bus){if(bus==null||!corbaConnected)return;JPanel body=new JPanel(new BorderLayout(0,12));body.setOpaque(false);JComboBox<StatusChoice> choice=new FormComboBox<StatusChoice>(new StatusChoice[]{new StatusChoice(BusStatus.EN_SERVICE,"Active"),new StatusChoice(BusStatus.EN_RETARD,"Delayed"),new StatusChoice(BusStatus.EN_PANNE,"Broken down"),new StatusChoice(BusStatus.HORS_LIGNE,"Offline")});for(int i=0;i<choice.getItemCount();i++)if(choice.getItemAt(i).status==bus.status)choice.setSelectedIndex(i);body.add(new FieldLabel("Status"),BorderLayout.NORTH);body.add(choice,BorderLayout.CENTER);JLabel error=new JLabel(" ");error.setForeground(CityMoveTokens.DANGER_TEXT);body.add(error,BorderLayout.SOUTH);JButton save=CityMoveButtons.primary("Save status");CityMoveDialog dialog=new CityMoveDialog(this,"Update bus status · "+bus.id,body,save,()->{});save.addActionListener(e->{StatusChoice selected=(StatusChoice)choice.getSelectedItem();if(selected==null)return;save.setEnabled(false);run(new Callable<Void>(){public Void call()throws Exception{control.updateBusStatus(bus.id,selected.status);return null;}},new Success<Void>(){public void accept(Void ignored){dialog.dispose();refresh();}} ,dialog,save,error);});dialog.setVisible(true);}
    private void acknowledge(AlertRecord alert,IncidentListView view){if(!corbaConnected||control==null)return;run(new Callable<Void>(){public Void call()throws Exception{control.acknowledgeAlert(alert.id);return null;}},new Success<Void>(){public void accept(Void ignored){refresh();}},view,alert.id);}
    private void resolve(IncidentDTO incident,IncidentListView view){if(!corbaConnected||control==null)return;run(new Callable<Void>(){public Void call()throws Exception{control.resolveIncident(incident.id);return null;}},new Success<Void>(){public void accept(Void ignored){refresh();}},view,incident.id);}
    private <T> void run(Callable<T> work,Success<T> success){execute(work,success,this::handleFailure);}
    private <T> void run(Callable<T> work,Success<T> success,IncidentListView view,String id){execute(work,success,failure->{if(failure instanceof SystemException)handleFailure(failure);view.showError(id,failure);});}
    private <T> void run(Callable<T> work,Success<T> success,JDialog dialog,JButton button,JLabel error){execute(work,success,failure->{error.setText(message(failure));button.setEnabled(corbaConnected);if(failure instanceof SystemException)handleFailure(failure);});}
    private <T> void execute(Callable<T> work,Success<T> success,Consumer<Throwable> failureHandler){if(busy||closing)return;busy=true;setManagementEnabled(false);new SwingWorker<T,Void>(){protected T doInBackground()throws Exception{return work.call();}protected void done(){busy=false;setManagementEnabled(corbaConnected);try{success.accept(get());}catch(Exception failure){Throwable cause=failure instanceof ExecutionException&&failure.getCause()!=null?failure.getCause():failure;failureHandler.accept(cause);}}}.execute();}
    private void handleFailure(Throwable failure){String text=message(failure);setMessage(text);if(failure instanceof SystemException){control=null;admin=null;passenger=null;setCorbaState(false);CorbaSession lost=session;session=null;if(lost!=null)new SwingWorker<Void,Void>(){protected Void doInBackground(){lost.close();return null;}}.execute();}}
    private String message(Throwable failure){Throwable current=failure;while(current!=null){if(current instanceof CityMoveException&&((CityMoveException)current).reason!=null)return ((CityMoveException)current).reason;current=current.getCause();}return failure==null||failure.getMessage()==null?(failure==null?"Operation failed.":failure.getClass().getSimpleName()):failure.getMessage();}

    private void startAlertConsumer(){if(alertThread!=null)return;alertThread=new Thread(()->{long delay=500L;boolean initial=true;while(!closing){try{if(alertConsumer==null){JmsAlertConsumer connected=new JmsAlertConsumer();connected.subscribe();if(closing){connected.close();break;}alertConsumer=connected;jmsConnected=true;final boolean firstConnect=initial;SwingUtilities.invokeLater(()->{jmsService.setText("Connected");jmsDot.setColor(CityMoveTokens.ACTIVE);if(firstConnect)statusText("JMS alert stream connected.");});initial=false;}AlertMessage message=alertConsumer.receive(500L);delay=500L;if(message!=null&&!closing)SwingUtilities.invokeLater(()->{if(message.getId()!=null){alertRecords.put(message.getId(),AlertRecord.from(message,resolveLineForBus(message.getBusId())));refreshIncidentViews();updateSidebarCount();updateHeader();}statusText("New alert · "+message.getMessage());});}catch(Exception failure){if(!closing){JmsAlertConsumer old=alertConsumer;alertConsumer=null;jmsConnected=false;if(old!=null)try{old.close();}catch(Exception ignored){}SwingUtilities.invokeLater(()->{jmsService.setText("Retrying");jmsDot.setColor(CityMoveTokens.DELAYED);sidebarFooter.repaint();});try{Thread.sleep(delay);}catch(InterruptedException stop){Thread.currentThread().interrupt();break;}delay=Math.min(30000L,delay*2L);}}}},"citymove-control-alerts");alertThread.setDaemon(true);alertThread.start();}
    private void statusText(String text){/* Service status is represented in the shared connection badges and inline messages. */}
    private void closeResources(){if(closing)return;closing=true;if(fleetTimer!=null)fleetTimer.stop();setEnabled(false);if(alertThread!=null)alertThread.interrupt();new SwingWorker<Void,Void>(){protected Void doInBackground(){JmsAlertConsumer c=alertConsumer;if(c!=null)try{c.close();}catch(Exception ignored){}if(session!=null)session.close();return null;}protected void done(){dispose();}}.execute();}

    private static final class ScrollableStack extends JPanel implements Scrollable {
        ScrollableStack(){setOpaque(false);setLayout(new BoxLayout(this,BoxLayout.Y_AXIS));}
        @Override public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
        @Override public int getScrollableUnitIncrement(Rectangle visibleRect,int orientation,int direction){return 16;}
        @Override public int getScrollableBlockIncrement(Rectangle visibleRect,int orientation,int direction){return 48;}
        @Override public boolean getScrollableTracksViewportWidth(){return true;}
        @Override public boolean getScrollableTracksViewportHeight(){return false;}
    }

    private static class StatusDot extends JComponent{private Color color=CityMoveTokens.OFFLINE;StatusDot(){setPreferredSize(new Dimension(9,9));setMinimumSize(new Dimension(9,9));setOpaque(false);}@Override protected void paintComponent(Graphics g){g.setColor(color);g.fillOval(0,1,8,8);}void setColor(Color value){color=value;repaint();}}
    private final class CountButton extends JButton{
        private final int count;
        CountButton(int count){
            this.count=count;setText("");
            CityMoveIcons.apply(this,CityMoveIcons.Name.BELL,18,CityMoveTokens.NAVY,"Open incidents");
            setPreferredSize(new Dimension(40,36));
            setBorder(BorderFactory.createLineBorder(CityMoveTokens.INPUT_BORDER,1,true));
            setBackground(CityMoveTokens.SURFACE);setOpaque(true);
        }
        @Override protected void paintComponent(Graphics graphics){
            super.paintComponent(graphics);
            if(count<=0)return;
            Graphics2D g=(Graphics2D)graphics.create();
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            Font font=CityMoveTokens.font(Font.BOLD,10);
            g.setFont(font);
            String text=count>99?"99+":String.valueOf(count);
            FontMetrics fm=g.getFontMetrics();
            int w=Math.max(16,fm.stringWidth(text)+8);
            int h=16;
            int x=getWidth()-w-2;
            int y=2;
            g.setColor(CityMoveTokens.CRITICAL);
            g.fillRoundRect(x,y,w,h,h,h);
            g.setColor(Color.WHITE);
            g.drawString(text,x+(w-fm.stringWidth(text))/2,y+(h+fm.getAscent()-fm.getDescent())/2);
            g.dispose();
        }
    }
    private final class IncidentListView extends JPanel{
        private final boolean compact;
        private String tab="open";
        private final JPanel rows=new ScrollableStack();
        private final JPanel tabsHost=new JPanel(new BorderLayout());
        private final JScrollPane scroll;
        private boolean actionsEnabled;
        IncidentListView(boolean compact){
            super(new BorderLayout(0,8));this.compact=compact;setOpaque(false);
            add(tabsHost,BorderLayout.NORTH);
            scroll=new JScrollPane(rows,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
            scroll.setBorder(BorderFactory.createEmptyBorder());scroll.setOpaque(false);scroll.getViewport().setOpaque(false);
            add(scroll,BorderLayout.CENTER);
            refresh();
        }
        void setActionsEnabled(boolean enabled){actionsEnabled=enabled;refresh();}
        void refresh(){
            tabsHost.removeAll();
            Map<String,String> labels=new LinkedHashMap<String,String>();
            labels.put("open","Open ("+entries("open").size()+")");
            labels.put("acknowledged","Acknowledged ("+entries("acknowledged").size()+")");
            labels.put("resolved","Resolved");
            SegmentedNavigation nav=new SegmentedNavigation(labels,tab,e->{tab=e.getActionCommand();refresh();});
            tabsHost.add(nav,BorderLayout.WEST);
            rows.removeAll();
            List<IncidentEntry> values=entries(tab);
            if(values.isEmpty()){
                rows.add(new EmptyState(!dataLoaded?"Loading...":"acknowledged".equals(tab)?"No acknowledged alerts.":"resolved".equals(tab)?"No resolved incidents.":"No open incidents.",null));
            }else{
                for(IncidentEntry entry:values)rows.add(incidentRow(entry));
            }
            rows.revalidate();rows.repaint();tabsHost.revalidate();tabsHost.repaint();
            SwingUtilities.invokeLater(()->scroll.getVerticalScrollBar().setValue(0));
        }
        void showError(String id,Throwable failure){incidentErrors.put(id,message(failure));refresh();}
        JPanel incidentRow(IncidentEntry entry){
            JPanel row=new JPanel(new BorderLayout(0,6));row.setOpaque(false);
            row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,CityMoveTokens.ROW_LINE),BorderFactory.createEmptyBorder(10,4,10,4)));
            JPanel top=new JPanel(new BorderLayout(8,0));top.setOpaque(false);
            top.add(alertBadge(entry.type),BorderLayout.WEST);
            JLabel time=new JLabel(relativeTime(entry.timestamp));time.setForeground(CityMoveTokens.TEXT_SECONDARY);time.setFont(CityMoveTokens.font(Font.PLAIN,12));
            top.add(time,BorderLayout.EAST);
            row.add(top,BorderLayout.NORTH);

            String linePart=entry.lineId==null||entry.lineId.trim().isEmpty()?null:entry.lineId;
            String description=entry.description==null||entry.description.trim().isEmpty()?"—":entry.description;
            JPanel copy=new JPanel(new BorderLayout(0,2));copy.setOpaque(false);
            JLabel headline=new JLabel(linePart==null?safe(entry.busId):safe(entry.busId)+" · "+linePart);
            headline.setForeground(CityMoveTokens.NAVY);headline.setFont(CityMoveTokens.font(Font.BOLD,13));
            JTextArea desc=new JTextArea(description);
            ((javax.swing.text.DefaultCaret)desc.getCaret()).setUpdatePolicy(javax.swing.text.DefaultCaret.NEVER_UPDATE);
            desc.setEditable(false);desc.setFocusable(false);desc.setOpaque(false);desc.setBorder(BorderFactory.createEmptyBorder());
            desc.setLineWrap(true);desc.setWrapStyleWord(true);
            desc.setForeground(CityMoveTokens.TEXT_BODY_2);desc.setFont(CityMoveTokens.font(Font.PLAIN,13));
            copy.add(headline,BorderLayout.NORTH);copy.add(desc,BorderLayout.CENTER);
            row.add(copy,BorderLayout.CENTER);

            JPanel bottom=new JPanel(new BorderLayout(8,4));bottom.setOpaque(false);
            JPanel buttons=new JPanel(new FlowLayout(FlowLayout.LEFT,8,0));buttons.setOpaque(false);
            if(actionsEnabled&&corbaConnected){
                if(entry.alert&&!entry.acknowledged){
                    JButton ack=CityMoveButtons.secondary("Acknowledge");
                    ack.addActionListener(e->acknowledge(entry.alertRecord,IncidentListView.this));
                    buttons.add(ack);
                }
                if(!entry.alert&&!entry.resolved){
                    JButton resolve=CityMoveButtons.primary("Resolve");
                    resolve.addActionListener(e->resolve(entry.incident,IncidentListView.this));
                    buttons.add(resolve);
                }
            }
            if(buttons.getComponentCount()>0)bottom.add(buttons,BorderLayout.WEST);
            String error=incidentErrors.get(key(entry));
            if(error!=null)bottom.add(new InlineMessage(InlineMessage.Kind.ERROR,error),BorderLayout.SOUTH);
            if(bottom.getComponentCount()>0)row.add(bottom,BorderLayout.SOUTH);
            row.setMaximumSize(new Dimension(Integer.MAX_VALUE,row.getPreferredSize().height));
            return row;
        }
    }
    private static String safe(String value){return value==null?"—":value;}
    private static final class AlertRecord{final String id,busId,lineId,type,message;final long timestamp;final boolean acknowledged,serverRecord;private AlertRecord(String id,String busId,String lineId,String type,String message,long timestamp,boolean acknowledged,boolean server){this.id=id;this.busId=busId;this.lineId=lineId;this.type=type;this.message=message;this.timestamp=timestamp;this.acknowledged=acknowledged;serverRecord=server;}static AlertRecord from(AlertDTO a,String lineId){return new AlertRecord(a.id,a.busId,lineId,a.alertType,a.message,a.timestamp,a.acknowledged,true);}static AlertRecord from(AlertMessage a,String lineId){return new AlertRecord(a.getId(),a.getBusId(),lineId,a.getAlertType(),a.getMessage(),a.getTimestamp(),a.isAcknowledged(),false);}}
    private static final class IncidentEntry{final boolean alert,resolved,acknowledged;final String id,busId,lineId,type,description;final long timestamp;final IncidentDTO incident;final AlertRecord alertRecord;private IncidentEntry(boolean alert,boolean resolved,boolean ack,String id,String bus,String line,String type,String description,long timestamp,IncidentDTO incident,AlertRecord record){this.alert=alert;this.resolved=resolved;acknowledged=ack;this.id=id;busId=bus;lineId=line;this.type=type;this.description=description;this.timestamp=timestamp;this.incident=incident;alertRecord=record;}static IncidentEntry alert(AlertRecord a){return new IncidentEntry(true,false,a.acknowledged,a.id,a.busId,a.lineId,a.type,a.message,a.timestamp,null,a);}static IncidentEntry incident(IncidentDTO i){return new IncidentEntry(false,i.resolved,false,i.id,i.busId,i.lineId,i.incidentType,i.description,i.resolved?i.resolvedAt:i.reportedAt,i,null);}}
    private static final class StatusChoice{final BusStatus status;final String label;StatusChoice(BusStatus status,String label){this.status=status;this.label=label;}public String toString(){return label;}}
    private interface Success<T>{void accept(T value);}
    private static final class FleetSnapshot{final BusDTO[] buses;final Map<String,EtaDTO> etas;FleetSnapshot(BusDTO[] b,Map<String,EtaDTO> e){buses=b==null?new BusDTO[0]:b;etas=e;}}
    private static final class Snapshot{final CorbaSession session;final ControlService control;final AdminService admin;final PassengerService passenger;final BusDTO[] fleet;final IncidentDTO[] incidents;final AlertDTO[] alerts;final LineDTO[] lines;final StationDTO[] stations;final Map<String,EtaDTO> etas;Snapshot(CorbaSession s,ControlService c,AdminService a,PassengerService p,BusDTO[] b,IncidentDTO[] i,AlertDTO[] al,LineDTO[] l,StationDTO[] st,Map<String,EtaDTO> e){session=s;control=c;admin=a;passenger=p;fleet=b;incidents=i;alerts=al;lines=l;stations=st;etas=e;}}

    private final class BusTableModel extends AbstractTableModel{private final String[] columns={"Bus","Line","Status","Speed","Next station","ETA"};private final List<BusDTO> rows=new ArrayList<BusDTO>();private Map<String,EtaDTO> etas=Collections.emptyMap();private StationDTO[] stationData=new StationDTO[0];void set(BusDTO[] buses,Map<String,EtaDTO> values,StationDTO[] stops){rows.clear();if(buses!=null)for(BusDTO b:buses)if(b!=null)rows.add(b);etas=values==null?Collections.<String,EtaDTO>emptyMap():new HashMap<String,EtaDTO>(values);stationData=stops==null?new StationDTO[0]:stops;fireTableDataChanged();}BusDTO getBusAt(int row){return rows.get(row);}List<BusDTO> getBuses(){return Collections.unmodifiableList(rows);}String getEta(String id){EtaDTO eta=etas.get(id);return eta==null?"—":eta.estimatedMinutes+" min";}public int getRowCount(){return rows.size();}public int getColumnCount(){return columns.length;}public String getColumnName(int c){return columns[c];}public Object getValueAt(int r,int c){BusDTO b=rows.get(r);switch(c){case 0:return b.id==null?"—":b.id;case 1:return b.lineId;case 2:return b.status;case 3:return validPosition(b)&&Double.isFinite(b.speedKmh)?String.format(Locale.ROOT,"%.0f km/h",b.speedKmh):"—";case 4:return station(b.targetStationId);default:return validPosition(b)?getEta(b.id):"—";}}private String station(String id){if(id==null)return "—";for(StationDTO s:stationData)if(id.equals(s.id))return s.name==null?"—":s.name;return "—";}}
}
