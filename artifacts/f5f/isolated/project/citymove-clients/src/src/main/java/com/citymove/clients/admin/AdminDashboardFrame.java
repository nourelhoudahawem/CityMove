package com.citymove.clients.admin;

import com.citymove.clients.common.CorbaSession;
import com.citymove.corba.*;
import com.citymove.ui.component.*;
import com.citymove.ui.dialog.CityMoveDialog;
import com.citymove.ui.icon.CityMoveIcons;
import com.citymove.ui.navigation.*;
import com.citymove.ui.theme.CityMoveTokens;
import com.citymove.ui.component.table.StatusCellRenderer;
import javax.swing.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.List;
import java.util.concurrent.Callable;

/** Administration application shell. CORBA work is always performed by SwingWorker. */
public final class AdminDashboardFrame extends JFrame {
    private static final String OVERVIEW="overview", BUSES="buses", LINES="lines", STATIONS="stations", TRIPS="trips";
    private static final ZoneId SCHEDULE_ZONE=ZoneId.of("Africa/Tunis");
    private static final DateTimeFormatter SCHEDULE_INPUT=DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private CorbaSession session;
    private BusDTO[] buses=new BusDTO[0]; private LineDTO[] lines=new LineDTO[0]; private StationDTO[] stations=new StationDTO[0]; private ScheduledTripDTO[] trips=new ScheduledTripDTO[0];
    private boolean connected, loading, scheduleOperationsAvailable; private String focusedBusId;
    private final BusTableModel busModel=new BusTableModel(); private final LineTableModel lineModel=new LineTableModel(); private final StationTableModel stationModel=new StationTableModel();
    private final ScheduledTripTableModel tripModel=new ScheduledTripTableModel();
    private JTable tripTable; private JButton addTripButton, editTripButton, deleteTripButton; private JLabel tripSupportNotice;
    private final JLabel connectionMessage=new JLabel(); private final JPanel messageHost=new JPanel(new BorderLayout());
    private ConnectionBadge connectionBadge=new ConnectionBadge(ConnectionBadge.State.DISCONNECTED,"Server disconnected");
    private AppSidebar sidebar; private NavigationController navigation; private JPanel headerRight, shellCenter; private AppHeader currentHeader;
    private final List<JTable> busTables=new ArrayList<JTable>(), lineTables=new ArrayList<JTable>(), stationTables=new ArrayList<JTable>();
    private final List<JComboBox<Choice>> busChoices=new ArrayList<JComboBox<Choice>>(), lineChoices=new ArrayList<JComboBox<Choice>>();
    private final List<Runnable> assignmentUpdates=new ArrayList<Runnable>();
    private final List<JButton> managementButtons=new ArrayList<JButton>();
    private final StatCard busStat=new StatCard("Total buses","—"), lineStat=new StatCard("Lines","—"), stationStat=new StatCard("Stations","—");

    public AdminDashboardFrame(){super("CityMove | Overview");setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);setMinimumSize(new Dimension(1000,650));setSize(1440,900);setLocationRelativeTo(null);buildShell();addWindowListener(new WindowAdapter(){@Override public void windowClosed(WindowEvent e){final CorbaSession closing=session;session=null;if(closing!=null)new Thread(new Runnable(){public void run(){closing.close();}},"citymove-admin-corba-close").start();}});}
    public void connect(){runWorker(new Callable<CorbaSession>(){public CorbaSession call()throws Exception{return CorbaSession.connectDefault();}},new Success<CorbaSession>(){public void accept(CorbaSession value){session=value;refreshData();}},new Failure(){public void accept(Throwable error){setDisconnected(error);}});}
    /** Visible for GUI smoke tests and application navigation checks. */
    public String getCurrentPageId(){return navigation==null?null:navigation.getSelectedId();}

    private void buildShell(){
        JPanel content=new JPanel(new BorderLayout(0,12));content.setBackground(CityMoveTokens.PAGE);
        headerRight=new JPanel(new FlowLayout(FlowLayout.RIGHT,12,0));JButton refresh=CityMoveButtons.secondary("Refresh");refresh.addActionListener(e->refreshData());managementButtons.add(refresh);headerRight.add(refresh);headerRight.add(connectionBadge);
        currentHeader=new AppHeader(pageTitle(OVERVIEW),"Network configuration: buses, lines and stations",headerRight);
        JPanel pages=new JPanel(new CardLayout());pages.setOpaque(false);navigation=new NavigationController(pages,(CardLayout)pages.getLayout());
        navigation.addPage(OVERVIEW,buildOverview());navigation.addPage(BUSES,buildBusPage());navigation.addPage(LINES,buildLinePage());navigation.addPage(STATIONS,buildStationPage());navigation.addPage(TRIPS,buildTripsPage());
        messageHost.setOpaque(false);messageHost.setVisible(false);content.add(messageHost,BorderLayout.NORTH);content.add(pages,BorderLayout.CENTER);
        List<NavItem> items=Arrays.asList(new NavItem(OVERVIEW,"Overview",CityMoveIcons.Name.OVERVIEW),new NavItem(BUSES,"Bus Management",CityMoveIcons.Name.BUS),new NavItem(LINES,"Line Management",CityMoveIcons.Name.ROUTE),new NavItem(STATIONS,"Station Management",CityMoveIcons.Name.MAP_PIN),new NavItem(TRIPS,"Scheduled Trips",CityMoveIcons.Name.ROUTE));
        sidebar=new AppSidebar("CityMove","Administration",items,OVERVIEW,id->{navigation.show(id);sidebar.setActive(id);updatePageHeader(id);});
        DashboardShell shell=new DashboardShell(sidebar,currentHeader,content);shellCenter=(JPanel)((BorderLayout)shell.getLayout()).getLayoutComponent(BorderLayout.CENTER);setContentPane(shell);showLoading();
    }
    private String pageTitle(String id){if(BUSES.equals(id))return "Bus Management";if(LINES.equals(id))return "Line Management";if(STATIONS.equals(id))return "Station Management";if(TRIPS.equals(id))return "Scheduled Trips";return "Overview";}
    private String pageSubtitle(String id){return TRIPS.equals(id)?"Planned trips and stop schedules (Africa/Tunis)":"Network configuration: buses, lines and stations";}
    private void updatePageHeader(String id){String title=pageTitle(id);setTitle("CityMove | "+title);if(shellCenter==null||currentHeader==null)return;AppHeader replacement=new AppHeader(title,pageSubtitle(id),headerRight);shellCenter.remove(currentHeader);currentHeader=replacement;shellCenter.add(currentHeader,BorderLayout.NORTH);shellCenter.revalidate();shellCenter.repaint();}

    private JPanel buildOverview(){JPanel root=new JPanel(new BorderLayout(0,16));root.setOpaque(false);JPanel stats=new JPanel(new GridLayout(1,3,16,0));stats.setOpaque(false);stats.add(busStat);stats.add(lineStat);stats.add(stationStat);root.add(stats,BorderLayout.NORTH);
        JPanel rows=new JPanel(new GridBagLayout());rows.setOpaque(false);
        GridBagConstraints c=new GridBagConstraints();c.fill=GridBagConstraints.BOTH;c.weightx=1;c.weighty=0.58;c.gridx=0;c.gridy=0;c.insets=new Insets(0,0,16,0);
        JPanel busAndAssignment=new JPanel(new GridBagLayout());busAndAssignment.setOpaque(false);
        GridBagConstraints top=new GridBagConstraints();top.gridy=0;top.fill=GridBagConstraints.BOTH;top.weighty=1;top.gridx=0;top.weightx=1;top.insets=new Insets(0,0,0,16);busAndAssignment.add(busCard(true),top);
        top.gridx=1;top.weightx=0;top.insets=new Insets(0,0,0,0);busAndAssignment.add(assignmentCard(),top);
        rows.add(busAndAssignment,c);
        c.gridy=1;c.weighty=0.42;c.insets=new Insets(0,0,0,0);
        JPanel lineAndStations=new JPanel(new GridLayout(1,2,16,0));lineAndStations.setOpaque(false);lineAndStations.add(lineCard(true));lineAndStations.add(stationCard(true));
        rows.add(lineAndStations,c);root.add(rows,BorderLayout.CENTER);return root;}
    private JPanel buildBusPage(){JPanel p=new JPanel(new BorderLayout(16,0));p.setOpaque(false);p.add(busCard(false),BorderLayout.CENTER);p.add(assignmentCard(),BorderLayout.EAST);return p;}
    private JPanel buildLinePage(){JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);p.add(lineCard(false));return p;}
    private JPanel buildStationPage(){JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);p.add(stationCard(false));return p;}
    private JPanel buildTripsPage(){
        Card card=new Card(new BorderLayout(0,12));
        addTripButton=addButton("Add scheduled trip",()->editScheduledTrip(null));
        JPanel heading=cardHeading("Scheduled Trips · Africa/Tunis",addTripButton);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));actions.setOpaque(false);
        editTripButton=CityMoveButtons.secondary("Edit selected");deleteTripButton=CityMoveButtons.danger("Delete selected");
        managementButtons.add(editTripButton);managementButtons.add(deleteTripButton);
        editTripButton.addActionListener(e->{int row=tripTable==null?-1:tripTable.getSelectedRow();if(row>=0)editScheduledTrip(tripModel.getRow(tripTable.convertRowIndexToModel(row)));});
        deleteTripButton.addActionListener(e->{int row=tripTable==null?-1:tripTable.getSelectedRow();if(row>=0)deleteScheduledTrip(tripModel.getRow(tripTable.convertRowIndexToModel(row)));});
        actions.add(editTripButton);actions.add(deleteTripButton);
        tripSupportNotice=new JLabel("Connect to a server to manage scheduled trips.");tripSupportNotice.setForeground(CityMoveTokens.TEXT_SECONDARY);
        JPanel toolbar=new JPanel(new BorderLayout(12,0));toolbar.setOpaque(false);toolbar.add(tripSupportNotice,BorderLayout.CENTER);toolbar.add(actions,BorderLayout.EAST);
        JPanel north=new JPanel(new BorderLayout(0,8));north.setOpaque(false);north.add(heading,BorderLayout.NORTH);north.add(toolbar,BorderLayout.SOUTH);card.add(north,BorderLayout.NORTH);
        tripTable=new DataTable(tripModel,42);tripTable.setAutoCreateRowSorter(true);configureTripTable(tripTable);tripTable.getSelectionModel().addListSelectionListener(e->refreshTripActions());
        card.add(tableArea(tripTable,"No scheduled trips yet."),BorderLayout.CENTER);
        JPanel page=new JPanel(new BorderLayout());page.setOpaque(false);page.add(card,BorderLayout.CENTER);return page;
    }
    private void configureTripTable(JTable table){
        TableColumnModel columns=table.getColumnModel();
        columns.getColumn(0).setMinWidth(170);columns.getColumn(0).setPreferredWidth(230);
        columns.getColumn(0).setCellRenderer(new CoordinateCellRenderer(CityMoveTokens.NAVY,Font.BOLD));
        columns.getColumn(1).setMinWidth(95);columns.getColumn(1).setPreferredWidth(115);
        columns.getColumn(1).setCellRenderer(new LineChipRenderer(false));
        columns.getColumn(2).setMinWidth(90);columns.getColumn(2).setPreferredWidth(115);
        columns.getColumn(3).setMinWidth(135);columns.getColumn(3).setPreferredWidth(155);
        columns.getColumn(4).setMinWidth(135);columns.getColumn(4).setPreferredWidth(155);
        columns.getColumn(5).setMinWidth(60);columns.getColumn(5).setPreferredWidth(75);columns.getColumn(5).setMaxWidth(95);
        DefaultTableCellRenderer stopsRenderer=new DefaultTableCellRenderer();stopsRenderer.setHorizontalAlignment(SwingConstants.CENTER);
        columns.getColumn(5).setCellRenderer(stopsRenderer);
    }
    private JPanel cardHeading(String title,JButton add){JPanel p=new JPanel(new BorderLayout());p.setOpaque(false);JLabel label=new JLabel(title.toUpperCase(Locale.ROOT));label.setForeground(CityMoveTokens.TEXT_SECONDARY);label.setFont(CityMoveTokens.font(CityMoveTokens.FontRole.CARD_LABEL));p.add(label,BorderLayout.WEST);if(add!=null)p.add(add,BorderLayout.EAST);return p;}
    private JButton addButton(String label,Runnable action){JButton b=CityMoveButtons.primary("+  "+label);b.addActionListener(e->action.run());managementButtons.add(b);return b;}
    private Card busCard(boolean compact){Card card=new Card(new BorderLayout(0,12));card.add(cardHeading("Buses",addButton("Add bus",()->editBus(null))),BorderLayout.NORTH);JTable table=new DataTable(busModel,40);configureActions(table,0);busTables.add(table);table.getSelectionModel().addListSelectionListener(e->{if(!e.getValueIsAdjusting()&&table.getSelectedRow()>=0){BusDTO bus=busModel.getRow(table.convertRowIndexToModel(table.getSelectedRow()));focusedBusId=bus.id;for(JComboBox<Choice> box:busChoices)select(box,bus.id);}});card.add(tableArea(table,"No buses yet."),BorderLayout.CENTER);return card;}
    private Card lineCard(boolean compact){Card card=new Card(new BorderLayout(0,12));card.add(cardHeading("Lines",addButton("Add line",()->editLine(null))),BorderLayout.NORTH);JTable table=new DataTable(lineModel,40);configureActions(table,1);lineTables.add(table);card.add(tableArea(table,"No lines yet."),BorderLayout.CENTER);return card;}
    private Card stationCard(boolean compact){Card card=new Card(new BorderLayout(0,12));card.add(cardHeading("Stations",addButton("Add station",()->editStation(null))),BorderLayout.NORTH);JTable table=new DataTable(stationModel,38);configureActions(table,2);stationTables.add(table);card.add(tableArea(table,"No stations yet."),BorderLayout.CENTER);return card;}
    private JPanel tableArea(JTable table,String emptyText){CardLayout layout=new CardLayout();JPanel wrap=new JPanel(layout);wrap.setOpaque(false);JScrollPane scroll=new JScrollPane(table);scroll.setBorder(BorderFactory.createEmptyBorder());wrap.add(scroll,"table");wrap.add(new EmptyState(emptyText,null),"empty");Runnable select=()->layout.show(wrap,table.getModel().getRowCount()==0?"empty":"table");table.getModel().addTableModelListener(e->select.run());select.run();return wrap;}
    private Card assignmentCard(){
        Card card=new Card();card.setLayout(new BoxLayout(card,BoxLayout.Y_AXIS));card.setPreferredSize(new Dimension(352,260));card.setMinimumSize(new Dimension(320,240));
        JPanel heading=cardHeading("Bus Assignment",null);heading.setAlignmentX(Component.LEFT_ALIGNMENT);heading.setMaximumSize(new Dimension(Integer.MAX_VALUE,heading.getPreferredSize().height));
        card.add(heading);card.add(Box.createVerticalStrut(12));
        JComboBox<Choice> busesBox=new FormComboBox<Choice>();JComboBox<Choice> linesBox=new FormComboBox<Choice>();linesBox.setRenderer(new LineChoiceRenderer());busChoices.add(busesBox);lineChoices.add(linesBox);
        card.add(field("Bus",busesBox));card.add(Box.createVerticalStrut(8));card.add(field("Assign to line",linesBox));
        JLabel current=new JLabel("Current line: —");current.setForeground(CityMoveTokens.TEXT_SECONDARY);current.setBorder(BorderFactory.createEmptyBorder(8,0,3,0));current.setAlignmentX(Component.LEFT_ALIGNMENT);card.add(current);
        JLabel count=new JLabel("Buses on line: —");count.setForeground(CityMoveTokens.TEXT_SECONDARY);count.setAlignmentX(Component.LEFT_ALIGNMENT);card.add(count);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));actions.setOpaque(false);actions.setAlignmentX(Component.LEFT_ALIGNMENT);
        JButton cancel=CityMoveButtons.secondary("Cancel"),assign=CityMoveButtons.primary("Assign bus");actions.add(cancel);actions.add(assign);
        actions.setMaximumSize(new Dimension(Integer.MAX_VALUE,actions.getPreferredSize().height));
        card.add(Box.createVerticalStrut(12));card.add(actions);card.add(Box.createVerticalGlue());
        Runnable update=()->{Choice b=(Choice)busesBox.getSelectedItem(),l=(Choice)linesBox.getSelectedItem();BusDTO selected=findBus(b==null?null:b.id);current.setText("Current line: "+displayLine(selected==null?null:selected.lineId));count.setText("Buses on Line "+(l==null?"—":displayLine(l.id))+": "+(l==null?"—":countBuses(l.id)));assign.setEnabled(connected&&selected!=null&&l!=null&&!same(selected.lineId,l.id));};
        assignmentUpdates.add(update);busesBox.addActionListener(e->update.run());linesBox.addActionListener(e->update.run());
        cancel.addActionListener(e->{busesBox.setSelectedIndex(-1);linesBox.setSelectedIndex(-1);update.run();});
        assign.addActionListener(e->{Choice b=(Choice)busesBox.getSelectedItem(),l=(Choice)linesBox.getSelectedItem();if(b!=null&&l!=null)assignBus(b.id,l.id);});
        return card;
    }
    private JPanel field(String title,JComponent input){JPanel p=new JPanel(new BorderLayout(0,6));p.setOpaque(false);p.add(new FieldLabel(title),BorderLayout.NORTH);p.add(input,BorderLayout.CENTER);p.setAlignmentX(Component.LEFT_ALIGNMENT);p.setMaximumSize(new Dimension(Integer.MAX_VALUE,p.getPreferredSize().height));return p;}
    private void configureActions(JTable table,int entity){if(entity==0){table.getColumnModel().getColumn(0).setMinWidth(76);table.getColumnModel().getColumn(0).setPreferredWidth(92);table.getColumnModel().getColumn(1).setMinWidth(82);table.getColumnModel().getColumn(1).setPreferredWidth(98);table.getColumnModel().getColumn(1).setCellRenderer(new LineChipRenderer(false));table.getColumnModel().getColumn(2).setMinWidth(112);table.getColumnModel().getColumn(2).setPreferredWidth(124);table.getColumnModel().getColumn(2).setCellRenderer(new StatusCellRenderer(value->{BusStatus status=(BusStatus)value;if(status==BusStatus.EN_SERVICE)return new StatusBadge("Active",StatusBadge.Tone.ACTIVE);if(status==BusStatus.EN_RETARD)return new StatusBadge("Delayed",StatusBadge.Tone.DELAYED);if(status==BusStatus.EN_PANNE)return new StatusBadge("Broken down",StatusBadge.Tone.BROKEN);return new StatusBadge(status==null?"—":"Offline",StatusBadge.Tone.OFFLINE);}));}if(entity==2){table.getColumnModel().getColumn(2).setCellRenderer(new LineChipRenderer(true));table.getColumnModel().getColumn(1).setCellRenderer(new CoordinateCellRenderer(CityMoveTokens.TEXT_SECONDARY,Font.PLAIN));}if(entity==1){table.getColumnModel().getColumn(0).setCellRenderer(new LineSummaryRenderer());TableCellRenderer orderRenderer=new DefaultTableCellRenderer(){@Override public Component getTableCellRendererComponent(JTable t,Object value,boolean selected,boolean focus,int row,int column){Component rendered=super.getTableCellRendererComponent(t,value,selected,focus,row,column);if(rendered instanceof JComponent)((JComponent)rendered).setToolTipText(value==null?null:value.toString());return rendered;}};table.getColumnModel().getColumn(1).setCellRenderer(orderRenderer);}int index=table.getColumnCount()-1;table.getColumnModel().getColumn(index).setCellRenderer(new ActionRenderer());table.getColumnModel().getColumn(index).setCellEditor(new ActionEditor(table,entity));TableColumn actions=table.getColumnModel().getColumn(index);actions.setMinWidth(134);actions.setPreferredWidth(142);actions.setMaxWidth(150);if(entity==1)table.setRowHeight(54);}
    private final class LineSummaryRenderer extends JPanel implements TableCellRenderer{private final JPanel swatch=new JPanel();private final JLabel name=new JLabel(),details=new JLabel();LineSummaryRenderer(){super(new BorderLayout(10,0));setOpaque(true);swatch.setPreferredSize(new Dimension(6,36));add(swatch,BorderLayout.WEST);JPanel copy=new JPanel(new GridLayout(2,1,0,2));copy.setOpaque(false);name.setFont(CityMoveTokens.font(Font.BOLD,14));name.setForeground(CityMoveTokens.NAVY);details.setFont(CityMoveTokens.font(Font.PLAIN,12));details.setForeground(CityMoveTokens.TEXT_SECONDARY);copy.add(name);copy.add(details);add(copy,BorderLayout.CENTER);}public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){setBackground(selected?CityMoveTokens.ACCENT_TINT:CityMoveTokens.SURFACE);if(value instanceof LineDTO){LineDTO line=(LineDTO)value;name.setText(line.name==null||line.name.trim().isEmpty()?line.id:line.name);details.setText(line.id+" · "+lineModel.stationCount(line)+" stations · "+lineModel.busCount(line.id)+" buses");details.setToolTipText(details.getText());try{swatch.setBackground(lineColor(line));}catch(RuntimeException ignored){swatch.setBackground(CityMoveTokens.LINE_1);}}return this;}}
    private class LineChoiceRenderer extends DefaultListCellRenderer{public Component getListCellRendererComponent(JList<?> list,Object value,int index,boolean selected,boolean focus){JLabel label=(JLabel)super.getListCellRendererComponent(list,value,index,selected,focus);if(value instanceof Choice){LineDTO line=findLine(((Choice)value).id);label.setIcon(line==null?null:new LineColorIcon(lineColor(line)));label.setIconTextGap(8);}else label.setIcon(null);return label;}}
    private static final class LineColorIcon implements Icon{private final Color color;LineColorIcon(Color color){this.color=color;}public int getIconWidth(){return 16;}public int getIconHeight(){return 6;}public void paintIcon(Component c,Graphics g,int x,int y){g.setColor(color);g.fillRoundRect(x,y,16,6,6,6);}}
    private Color lineColor(LineDTO line){if(line!=null&&"L1".equals(line.id))return CityMoveTokens.LINE_1;if(line!=null&&"L2".equals(line.id))return CityMoveTokens.LINE_2;if(line!=null&&"L3".equals(line.id))return CityMoveTokens.LINE_3;try{return Color.decode(line.colorHex);}catch(RuntimeException ex){return CityMoveTokens.OFFLINE;}}
    private LineDTO findLine(String id){if(id!=null)for(LineDTO line:lines)if(id.equals(line.id))return line;return null;}
    private static final class CoordinateCellRenderer extends DefaultTableCellRenderer{private final Color ink;CoordinateCellRenderer(Color ink,int style){this.ink=ink;setHorizontalAlignment(SwingConstants.LEFT);setForeground(ink);setFont(CityMoveTokens.font(style,12));}public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){Component cell=super.getTableCellRendererComponent(table,value,selected,focus,row,column);cell.setForeground(selected?CityMoveTokens.NAVY:ink);setToolTipText(value==null?null:String.valueOf(value));return cell;}}
    private final class LineChipRenderer extends JPanel implements TableCellRenderer{private final boolean multiple;LineChipRenderer(boolean multiple){super(new FlowLayout(FlowLayout.LEFT,4,0));this.multiple=multiple;setOpaque(true);}public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){removeAll();setBackground(selected?CityMoveTokens.ACCENT_TINT:table.getBackground());if(value==null||"—".equals(value)){JLabel empty=new JLabel(multiple?"—":"Unassigned");empty.setForeground(CityMoveTokens.OFFLINE_TEXT);add(empty);}else{String[] ids=multiple?String.valueOf(value).split(",\\s*"):new String[]{String.valueOf(value)};for(String id:ids){int n=lineNumber(id);add(new LineChip("Line "+n,n,multiple));}}return this;}}
    private int lineNumber(String id){for(int i=id.length()-1;i>=0;i--)if(!Character.isDigit(id.charAt(i))){if(i+1<id.length())try{return Integer.parseInt(id.substring(i+1));}catch(NumberFormatException ignored){}break;}return 0;}
    private JButton actionButton(String label,CityMoveButtons.Kind kind){JButton button=CityMoveButtons.create(label,kind,CityMoveButtons.Size.SMALL);button.setMargin(new Insets(2,4,2,4));Insets border=button.getInsets();int width=button.getFontMetrics(button.getFont()).stringWidth(label)+border.left+border.right+8;Dimension size=new Dimension(width,28);button.setMinimumSize(size);button.setPreferredSize(size);button.setMaximumSize(size);return button;}
    private final class ActionRenderer extends JPanel implements TableCellRenderer{ActionRenderer(){setOpaque(true);setLayout(new FlowLayout(FlowLayout.CENTER,4,0));add(actionButton("Edit",CityMoveButtons.Kind.SECONDARY));add(actionButton("Delete",CityMoveButtons.Kind.DANGER));}public Component getTableCellRendererComponent(JTable t,Object v,boolean s,boolean f,int r,int c){setBackground(s?CityMoveTokens.ACCENT_TINT:CityMoveTokens.SURFACE);return this;}}
    private final class ActionEditor extends AbstractCellEditor implements TableCellEditor{private final JPanel panel=new JPanel(new FlowLayout(FlowLayout.CENTER,4,0));private final JButton edit=actionButton("Edit",CityMoveButtons.Kind.SECONDARY),del=actionButton("Delete",CityMoveButtons.Kind.DANGER);private final JTable table;private final int type;private int row;ActionEditor(JTable table,int type){this.table=table;this.type=type;panel.add(edit);panel.add(del);edit.addActionListener(e->{int model=table.convertRowIndexToModel(row);stopCellEditing();if(type==0)editBus(busModel.getRow(model));else if(type==1)editLine(lineModel.getRow(model));else editStation(stationModel.getRow(model));});del.addActionListener(e->{int model=table.convertRowIndexToModel(row);stopCellEditing();if(type==0)deleteBus(busModel.getRow(model));else if(type==1)deleteLine(lineModel.getRow(model));else deleteStation(stationModel.getRow(model));});}public Component getTableCellEditorComponent(JTable t,Object value,boolean selected,int row,int col){this.row=row;panel.setBackground(selected?CityMoveTokens.ACCENT_TINT:CityMoveTokens.SURFACE);edit.setEnabled(connected);del.setEnabled(connected);return panel;}public Object getCellEditorValue(){return Boolean.TRUE;}}

    private void refreshData(){if(session==null){connect();return;}if(loading)return;loading=true;setManagementEnabled(false);runWorker(new Callable<Snapshot>(){public Snapshot call()throws Exception{AdminService admin=session.adminService();BusDTO[] loadedBuses=admin.listAllBuses();LineDTO[] loadedLines=admin.listAllLines();StationDTO[] loadedStations=admin.listAllStations();try{return new Snapshot(loadedBuses,loadedLines,loadedStations,admin.listScheduledTrips(),true);}catch(org.omg.CORBA.BAD_OPERATION unsupported){return new Snapshot(loadedBuses,loadedLines,loadedStations,new ScheduledTripDTO[0],false);}}},new Success<Snapshot>(){public void accept(Snapshot s){loading=false;connected=true;buses=s.buses;lines=s.lines;stations=s.stations;trips=s.trips;scheduleOperationsAvailable=s.scheduleOperationsAvailable;refreshModels();setConnection(true,null);setManagementEnabled(true);}},new Failure(){public void accept(Throwable t){loading=false;setDisconnected(t);}});}
    private void refreshModels(){busModel.setRows(buses);lineModel.setRows(lines,stations,buses);stationModel.setRows(stations,lines);tripModel.setRows(trips);busStat.setValue(String.valueOf(buses.length));lineStat.setValue(String.valueOf(lines.length));stationStat.setValue(String.valueOf(stations.length));syncChoices();refreshTripActions();}
    private void syncChoices(){for(JComboBox<Choice> box:busChoices){Object old=box.getSelectedItem();String id=old instanceof Choice?((Choice)old).id:focusedBusId;box.removeAllItems();for(BusDTO bus:buses)box.addItem(new Choice(bus.id,bus.id));if(id==null)box.setSelectedIndex(-1);else select(box,id);}for(JComboBox<Choice> box:lineChoices){Object old=box.getSelectedItem();String id=old instanceof Choice?((Choice)old).id:null;box.removeAllItems();for(LineDTO line:lines)box.addItem(new Choice(line.id,displayLine(line.id)));if(id==null)box.setSelectedIndex(-1);else select(box,id);}}
    private void select(JComboBox<Choice> box,String id){if(id==null)return;for(int i=0;i<box.getItemCount();i++)if(id.equals(box.getItemAt(i).id)){box.setSelectedIndex(i);return;}}
    private void setConnection(boolean ok,Throwable error){connected=ok;headerRight.remove(connectionBadge);connectionBadge=new ConnectionBadge(ok?ConnectionBadge.State.CONNECTED:ConnectionBadge.State.DISCONNECTED,ok?"Server connected":"Server disconnected");headerRight.add(connectionBadge);headerRight.revalidate();headerRight.repaint();if(ok){messageHost.removeAll();messageHost.setVisible(false);} }
    private void setDisconnected(Throwable error){connected=false;setManagementEnabled(false);headerRight.remove(connectionBadge);connectionBadge=new ConnectionBadge(ConnectionBadge.State.DISCONNECTED,"Server disconnected");headerRight.add(connectionBadge);headerRight.revalidate();headerRight.repaint();messageHost.removeAll();InlineMessage msg=new InlineMessage(InlineMessage.Kind.ERROR,"Live data unavailable. Showing last known information.");messageHost.add(msg,BorderLayout.CENTER);messageHost.setVisible(true);messageHost.revalidate();messageHost.repaint();}
    private void showLoading(){messageHost.add(new InlineMessage(InlineMessage.Kind.INFO,"Loading..."),BorderLayout.CENTER);messageHost.setVisible(true);}
    private void setManagementEnabled(boolean enabled){for(JButton b:managementButtons)b.setEnabled(enabled);for(Runnable update:assignmentUpdates)update.run();for(JTable t:busTables)t.repaint();for(JTable t:lineTables)t.repaint();for(JTable t:stationTables)t.repaint();refreshTripActions();}
    private void refreshTripActions(){boolean supported=connected&&scheduleOperationsAvailable&&!loading;if(addTripButton!=null)addTripButton.setEnabled(supported);if(editTripButton!=null)editTripButton.setEnabled(supported&&tripTable!=null&&tripTable.getSelectedRow()>=0);if(deleteTripButton!=null)deleteTripButton.setEnabled(supported&&tripTable!=null&&tripTable.getSelectedRow()>=0);if(tripSupportNotice!=null){tripSupportNotice.setText(!connected?"Connect to a server to manage scheduled trips.":loading?"Loading scheduled trips...":supported?"Times are entered and displayed in Africa/Tunis.":"This server version does not support scheduled-trip management.");}}
    private BusDTO findBus(String id){if(id!=null)for(BusDTO b:buses)if(id.equals(b.id))return b;return null;}
    private int countBuses(String line){int n=0;for(BusDTO b:buses)if(same(line,b.lineId))n++;return n;}
    private String displayLine(String id){if(id==null||id.trim().isEmpty())return "—";for(LineDTO l:lines)if(id.equals(l.id))return l.name==null||l.name.isEmpty()?id:l.name;return id;}
    private boolean same(String a,String b){return a==null?b==null:a.equals(b);}
    private void assignBus(String bus,String line){perform(new Callable<Void>(){public Void call()throws Exception{session.adminService().assignBusToLine(bus,line);return null;}},"Bus assigned.");}

    private void editScheduledTrip(ScheduledTripDTO existing){
        final String tripId=existing==null?"TRIP-"+UUID.randomUUID().toString().toUpperCase(Locale.ROOT):existing.tripId;
        JPanel body=formBody();
        JLabel idValue=new JLabel(tripId);idValue.setForeground(CityMoveTokens.TEXT_SECONDARY);idValue.setToolTipText(tripId);
        JComboBox<Choice> lineBox=new FormComboBox<Choice>();
        for(LineDTO line:lines)lineBox.addItem(new Choice(line.id,displayLine(line.id)+" ("+line.id+")"));
        JComboBox<Choice> busBox=new FormComboBox<Choice>();
        JTextField departure=new FormTextField();departure.setToolTipText("yyyy-MM-dd HH:mm in Africa/Tunis");
        if(existing!=null)departure.setText(formatScheduleTime(existing.departureAtEpochMillis));
        JPanel stopFields=new JPanel(new GridLayout(0,2,10,8));stopFields.setOpaque(false);stopFields.setBorder(BorderFactory.createEmptyBorder(6,8,6,8));
        Map<String,JTextField> arrivalFields=new LinkedHashMap<String,JTextField>();
        if(existing!=null)select(lineBox,existing.lineId);
        addField(body,"Trip ID (generated and fixed)",idValue,false);
        addField(body,"Line",lineBox,true);
        addField(body,"Assigned bus (optional)",busBox,false);
        addField(body,"Departure · Africa/Tunis (yyyy-MM-dd HH:mm)",departure,true);
        FieldLabel stopsLabel=new FieldLabel("Planned station arrivals · Africa/Tunis");stopsLabel.setAlignmentX(Component.LEFT_ALIGNMENT);body.add(stopsLabel);
        body.add(Box.createVerticalStrut(6));
        JScrollPane stopsScroll=new JScrollPane(stopFields,JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED,JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);stopsScroll.setPreferredSize(new Dimension(480,170));stopsScroll.setAlignmentX(Component.LEFT_ALIGNMENT);body.add(stopsScroll);
        JTextArea error=dialogErrorLabel();body.add(Box.createVerticalStrut(8));body.add(error);
        Runnable rebuildStops=()->{
            stopFields.removeAll();arrivalFields.clear();Choice selected=(Choice)lineBox.getSelectedItem();LineDTO line=selected==null?null:findLine(selected.id);
            if(line!=null&&line.stationIds!=null)for(int i=0;i<line.stationIds.length;i++){
                String stationId=line.stationIds[i];String name=stationName(stationId);
                if(i==0){stopFields.add(new JLabel(name+" · departure time"));stopFields.add(new JLabel("Same as trip departure"));continue;}
                JTextField time=new FormTextField();time.setToolTipText("yyyy-MM-dd HH:mm in Africa/Tunis");
                if(existing!=null&&existing.lineId.equals(line.id)&&existing.stops!=null){for(ScheduledStopDTO stop:existing.stops)if(stationId.equals(stop.stationId)){time.setText(formatScheduleTime(stop.plannedArrivalAtEpochMillis));break;}}
                stopFields.add(new JLabel(name+" · "+stationId));stopFields.add(time);arrivalFields.put(stationId,time);
            }
            fillTripBusChoices(busBox,line==null?null:line.id,existing==null?null:existing.busId);
            stopFields.revalidate();stopFields.repaint();
        };
        lineBox.addActionListener(e->rebuildStops.run());rebuildStops.run();
        JButton action=CityMoveButtons.primary(existing==null?"Create trip":"Save trip");
        CityMoveDialog dialog=new CityMoveDialog(this,existing==null?"Create scheduled trip":"Edit scheduled trip",body,action,()->{});
        action.addActionListener(e->{
            try{
                Choice selectedLine=(Choice)lineBox.getSelectedItem();if(selectedLine==null)throw new IllegalArgumentException("Select a line.");
                LocalDateTime departureLocal=LocalDateTime.parse(departure.getText().trim(),SCHEDULE_INPUT);Instant departureAt=departureLocal.atZone(SCHEDULE_ZONE).toInstant();
                LineDTO line=findLine(selectedLine.id);if(line==null||line.stationIds==null||line.stationIds.length<2)throw new IllegalArgumentException("A scheduled trip must contain at least two distinct stations.");
                Set<String> distinctStations=new HashSet<String>();for(String stationId:line.stationIds)if(stationId==null||stationId.trim().isEmpty()||!distinctStations.add(stationId))throw new IllegalArgumentException("The selected line must contain distinct, valid stations for a scheduled trip.");
                ScheduledStopDTO[] stops=new ScheduledStopDTO[line.stationIds.length];stops[0]=new ScheduledStopDTO(line.stationIds[0],departureAt.toEpochMilli());
                for(int i=1;i<line.stationIds.length;i++){
                    String stationId=line.stationIds[i];JTextField time=arrivalFields.get(stationId);if(time==null||time.getText().trim().isEmpty())throw new IllegalArgumentException("Enter a planned arrival for "+stationName(stationId)+".");
                    Instant at=LocalDateTime.parse(time.getText().trim(),SCHEDULE_INPUT).atZone(SCHEDULE_ZONE).toInstant();stops[i]=new ScheduledStopDTO(stationId,at.toEpochMilli());
                }
                Choice selectedBus=(Choice)busBox.getSelectedItem();String busId=selectedBus==null?"":selectedBus.id;
                ScheduledTripDTO trip=new ScheduledTripDTO(tripId,selectedLine.id,busId,departureAt.toEpochMilli(),stops);
                dialog.dispose();perform(new Callable<ScheduledTripDTO>(){public ScheduledTripDTO call()throws Exception{return existing==null?session.adminService().createScheduledTrip(trip):session.adminService().updateScheduledTrip(trip);}},existing==null?"Scheduled trip created.":"Scheduled trip saved.");
            }catch(Exception ex){error.setText(ex instanceof java.time.format.DateTimeParseException?"Use the format yyyy-MM-dd HH:mm in Africa/Tunis.":(ex.getMessage()==null?"Check the scheduled times.":ex.getMessage()));}
        });
        dialog.setVisible(true);
    }

    private void fillTripBusChoices(JComboBox<Choice> box,String lineId,String selectedBusId){
        String keep=selectedBusId;Object current=box.getSelectedItem();if(current instanceof Choice&&!((Choice)current).id.isEmpty())keep=((Choice)current).id;
        box.removeAllItems();box.addItem(new Choice("","Unassigned"));
        if(lineId!=null)for(BusDTO bus:buses)if(lineId.equals(bus.lineId))box.addItem(new Choice(bus.id,bus.id));
        select(box,keep);
    }

    private String formatScheduleTime(long epochMillis){return SCHEDULE_INPUT.format(LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis),SCHEDULE_ZONE));}

    private void deleteScheduledTrip(ScheduledTripDTO trip){
        confirmDelete("Delete scheduled trip",trip.tripId,new Callable<Void>(){public Void call()throws Exception{session.adminService().removeScheduledTrip(trip.tripId);return null;}});
    }

    private void editBus(BusDTO existing){JPanel body=formBody();JTextField id=new FormTextField(),plate=new FormTextField();JComboBox<Choice> line=new FormComboBox<Choice>();for(LineDTO item:lines)line.addItem(new Choice(item.id,displayLine(item.id)));if(existing!=null){id.setText(existing.id);id.setEditable(false);plate.setText(nullToEmpty(existing.plateNumber));select(line,existing.lineId);}JTextArea error=dialogErrorLabel();addField(body,"Bus ID",id,existing==null);addField(body,"Plate number",plate,true);addField(body,"Assigned line",line,true);body.add(error);JButton action=CityMoveButtons.primary(existing==null?"Add bus":"Save changes");CityMoveDialog dialog=new CityMoveDialog(this,existing==null?"Add bus":"Edit bus",body,action,()->{});action.addActionListener(e->{String busId=id.getText().trim(),plateValue=plate.getText().trim();Choice selected=(Choice)line.getSelectedItem();if(existing==null&&busId.isEmpty()){error.setText("Bus ID is required.");return;}if(plateValue.isEmpty()){error.setText("Plate number is required.");return;}if(selected==null){error.setText("Assigned line is required.");return;}dialog.dispose();perform(new Callable<Object>(){public Object call()throws Exception{AdminService a=session.adminService();return existing==null?a.addBus(busId,plateValue,selected.id):a.updateBus(existing.id,plateValue,selected.id);}},"Bus saved.");});dialog.setVisible(true);}
    private void editStation(StationDTO existing){JPanel body=formBody();JTextField id=new FormTextField(),name=new FormTextField(),x=new FormTextField(),y=new FormTextField();if(existing!=null){id.setText(existing.id);id.setEditable(false);name.setText(nullToEmpty(existing.name));x.setText(String.valueOf(existing.x));y.setText(String.valueOf(existing.y));}JTextArea error=dialogErrorLabel();addField(body,"Station ID",id,existing==null);addField(body,"Station name",name,true);addField(body,"X coordinate",x,true);addField(body,"Y coordinate",y,true);body.add(error);JButton action=CityMoveButtons.primary(existing==null?"Add station":"Save changes");CityMoveDialog dialog=new CityMoveDialog(this,existing==null?"Add station":"Edit station",body,action,()->{});action.addActionListener(e->{try{String stationId=id.getText().trim(),stationName=name.getText().trim();double px=Double.parseDouble(x.getText().trim()),py=Double.parseDouble(y.getText().trim());if((existing==null&&stationId.isEmpty())||stationName.isEmpty()||!Double.isFinite(px)||!Double.isFinite(py))throw new IllegalArgumentException();dialog.dispose();perform(new Callable<Object>(){public Object call()throws Exception{AdminService a=session.adminService();return existing==null?a.addStation(stationId,stationName,px,py):a.updateStation(existing.id,stationName,px,py);}},"Station saved.");}catch(Exception ex){error.setText("Enter a name and finite numeric X and Y coordinates.");}});dialog.setVisible(true);}
    private void editLine(LineDTO existing){JPanel body=formBody();JTextField id=new FormTextField(),name=new FormTextField(),color=new FormTextField();JPanel order=new JPanel(new GridLayout(2,1,0,8));order.setOpaque(false);order.setAlignmentX(Component.LEFT_ALIGNMENT);List<Choice> ordered=new ArrayList<Choice>();if(existing!=null){id.setText(existing.id);id.setEditable(false);name.setText(nullToEmpty(existing.name));color.setText(nullToEmpty(existing.colorHex));if(existing.stationIds!=null)for(String sid:existing.stationIds)ordered.add(new Choice(sid,stationName(sid)));}JComboBox<Choice> available=new FormComboBox<Choice>();for(StationDTO s:stations)available.addItem(new Choice(s.id,s.name));JButton add=CityMoveButtons.secondary("Add station"),remove=CityMoveButtons.secondary("Remove selected"),up=CityMoveButtons.secondary("Move up"),down=CityMoveButtons.secondary("Move down");JList<Choice> list=new JList<Choice>(new DefaultListModel<Choice>());DefaultListModel<Choice> model=(DefaultListModel<Choice>)list.getModel();for(Choice c:ordered)model.addElement(c);add.addActionListener(e->{Choice c=(Choice)available.getSelectedItem();if(c!=null)model.addElement(c);});remove.addActionListener(e->{int i=list.getSelectedIndex();if(i>=0)model.remove(i);});up.addActionListener(e->move(model,list,-1));down.addActionListener(e->move(model,list,1));JPanel addRow=new JPanel(new GridLayout(1,2,8,0));addRow.setOpaque(false);addRow.add(available);addRow.add(add);JPanel orderRow=new JPanel(new GridLayout(1,3,6,0));orderRow.setOpaque(false);orderRow.add(remove);orderRow.add(up);orderRow.add(down);order.add(addRow);order.add(orderRow);order.setMaximumSize(new Dimension(Integer.MAX_VALUE,order.getPreferredSize().height));addField(body,"Line ID",id,existing==null);addField(body,"Line name",name,true);addField(body,"Color",color,true);FieldLabel stationsLabel=new FieldLabel("Ordered stations");stationsLabel.setAlignmentX(Component.LEFT_ALIGNMENT);body.add(stationsLabel);body.add(Box.createVerticalStrut(6));body.add(order);body.add(Box.createVerticalStrut(8));JScrollPane stationList=new JScrollPane(list);stationList.setPreferredSize(new Dimension(380,112));stationList.setAlignmentX(Component.LEFT_ALIGNMENT);body.add(stationList);body.add(Box.createVerticalStrut(8));JTextArea error=dialogErrorLabel();body.add(error);JButton action=CityMoveButtons.primary(existing==null?"Add line":"Save changes");CityMoveDialog dialog=new CityMoveDialog(this,existing==null?"Add line":"Edit line",body,action,()->{});action.addActionListener(e->{String lineId=id.getText().trim(),lineName=name.getText().trim(),hex=color.getText().trim();if((existing==null&&lineId.isEmpty())||lineName.isEmpty()||hex.isEmpty()){error.setText("Line ID, name and color are required.");return;}String[] ids=new String[model.size()];for(int i=0;i<ids.length;i++)ids[i]=model.get(i).id;dialog.dispose();perform(new Callable<Object>(){public Object call()throws Exception{AdminService a=session.adminService();return existing==null?a.addLine(lineId,lineName,hex,ids):a.updateLine(existing.id,lineName,hex,ids);}},"Line saved.");});dialog.setVisible(true);}
    private void move(DefaultListModel<Choice> m,JList<Choice> list,int offset){int i=list.getSelectedIndex(),j=i+offset;if(i<0||j<0||j>=m.size())return;Choice c=m.remove(i);m.add(j,c);list.setSelectedIndex(j);}
    private JPanel formBody(){JPanel p=new JPanel();p.setOpaque(false);p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));p.setBorder(BorderFactory.createEmptyBorder(0,0,4,14));return p;}
    private JTextArea dialogErrorLabel(){JTextArea area=new JTextArea(" ");area.setEditable(false);area.setFocusable(false);area.setOpaque(false);area.setLineWrap(true);area.setWrapStyleWord(true);area.setBorder(BorderFactory.createEmptyBorder());area.setFont(CityMoveTokens.font(Font.PLAIN,12));area.setForeground(CityMoveTokens.DANGER_TEXT);area.setAlignmentX(Component.LEFT_ALIGNMENT);return area;}
    private void addField(JPanel body,String label,JComponent input,boolean required){body.add(field(label+(required?" *":""),input));body.add(Box.createVerticalStrut(12));}
    private void deleteBus(BusDTO b){confirmDelete("Delete bus",b.id,new Callable<Void>(){public Void call()throws Exception{session.adminService().removeBus(b.id);return null;}});}
    private void deleteLine(LineDTO l){confirmDelete("Delete line",l.name,new Callable<Void>(){public Void call()throws Exception{session.adminService().removeLine(l.id);return null;}});}
    private void deleteStation(StationDTO s){confirmDelete("Delete station",s.name,new Callable<Void>(){public Void call()throws Exception{session.adminService().removeStation(s.id);return null;}});}
    private void confirmDelete(String title,String item,Callable<Void> operation){JPanel body=new JPanel(new BorderLayout(0,12));body.setOpaque(false);body.add(new JLabel("Delete “"+item+"”?"),BorderLayout.NORTH);JTextArea error=dialogErrorLabel();body.add(error,BorderLayout.CENTER);JButton delete=CityMoveButtons.danger("Delete");CityMoveDialog d=new CityMoveDialog(this,title,body,delete,()->{});delete.addActionListener(e->{if(!connected){error.setText("Server disconnected. Try again when connected.");return;}delete.setEnabled(false);runWorker(operation,new Success<Void>(){public void accept(Void ignored){d.dispose();setConnectedMessage(title.replace("Delete ","")+" deleted.");refreshData();}},new Failure(){public void accept(Throwable failure){error.setText(errorText(failure));delete.setEnabled(true);}});});d.setVisible(true);}
    private void perform(Callable<?> call,String success){if(!connected){setDisconnected(null);return;}runWorker(call,new Success<Object>(){public void accept(Object ignored){setConnectedMessage(success);refreshData();}},new Failure(){public void accept(Throwable error){showOperationError(error);}});}
    private void setConnectedMessage(String text){messageHost.removeAll();messageHost.add(new InlineMessage(InlineMessage.Kind.INFO,text),BorderLayout.CENTER);messageHost.setVisible(true);messageHost.revalidate();}
    private void showOperationError(Throwable error){messageHost.removeAll();messageHost.add(new InlineMessage(InlineMessage.Kind.ERROR,errorText(error)),BorderLayout.CENTER);messageHost.setVisible(true);messageHost.revalidate();messageHost.repaint();}
    private String errorText(Throwable error){Throwable t=error;while(t!=null){if(t instanceof CityMoveException&&((CityMoveException)t).reason!=null)return ((CityMoveException)t).reason;t=t.getCause();}return error==null?"Operation failed.":(error.getMessage()==null?"Operation failed.":error.getMessage());}
    private void runWorker(Callable<?> call,Success success,Failure failure){new SwingWorker<Object,Void>(){protected Object doInBackground()throws Exception{return call.call();}protected void done(){try{success.accept(get());}catch(Exception e){Throwable cause=e.getCause()==null?e:e.getCause();failure.accept(cause);}}}.execute();}
    private String stationName(String id){for(StationDTO s:stations)if(id.equals(s.id))return s.name;return "—";}
    private String nullToEmpty(String value){return value==null?"":value;}
    private static final class Choice{final String id,label;Choice(String id,String label){this.id=id;this.label=label==null?"—":label;}public String toString(){return label;}}
    private static final class Snapshot{final BusDTO[] buses;final LineDTO[] lines;final StationDTO[] stations;final ScheduledTripDTO[] trips;final boolean scheduleOperationsAvailable;Snapshot(BusDTO[] b,LineDTO[] l,StationDTO[] s,ScheduledTripDTO[] t,boolean supported){buses=b==null?new BusDTO[0]:b;lines=l==null?new LineDTO[0]:l;stations=s==null?new StationDTO[0]:s;trips=t==null?new ScheduledTripDTO[0]:t;scheduleOperationsAvailable=supported;}}
    private interface Success<T>{void accept(T value);}private interface Failure{void accept(Throwable error);}
}

