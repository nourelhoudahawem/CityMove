package com.citymove.clients.admin;

import com.citymove.corba.BusDTO;
import com.citymove.corba.BusStatus;
import com.citymove.corba.LineDTO;
import com.citymove.corba.StationDTO;
import javax.swing.table.AbstractTableModel;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** App-specific table models. The shared citymove-ui module owns presentation only. */
final class BusTableModel extends AbstractTableModel {
    private static final String[] COLUMNS={"Bus ID","Assigned line","Status","Actions"};
    private List<BusDTO> rows=Collections.emptyList();
    void setRows(BusDTO[] values){rows=copy(values);fireTableDataChanged();}
    BusDTO getRow(int index){return rows.get(index);}
    List<BusDTO> getRows(){return rows;}
    @Override public int getRowCount(){return rows.size();}
    @Override public int getColumnCount(){return COLUMNS.length;}
    @Override public String getColumnName(int column){return COLUMNS[column];}
    @Override public Object getValueAt(int row,int column){BusDTO bus=rows.get(row);switch(column){case 0:return bus.id;case 1:return bus.lineId;case 2:return bus.status;default:return Boolean.TRUE;}}
    @Override public boolean isCellEditable(int row,int column){return column==3;}
    private static List<BusDTO> copy(BusDTO[] values){List<BusDTO> result=new ArrayList<BusDTO>();if(values!=null)Collections.addAll(result,values);return result;}
}

final class LineTableModel extends AbstractTableModel {
    private static final String[] COLUMNS={"Line","Station order","Actions"};
    private List<LineDTO> rows=Collections.emptyList(); private List<StationDTO> stations=Collections.emptyList(); private List<BusDTO> buses=Collections.emptyList();
    void setRows(LineDTO[] lines,StationDTO[] stationData,BusDTO[] busData){rows=copy(lines);stations=copy(stationData);buses=copy(busData);fireTableDataChanged();}
    LineDTO getRow(int index){return rows.get(index);}
    @Override public int getRowCount(){return rows.size();}
    @Override public int getColumnCount(){return COLUMNS.length;}
    @Override public String getColumnName(int column){return COLUMNS[column];}
    @Override public Object getValueAt(int row,int column){LineDTO line=rows.get(row);switch(column){case 0:return line;case 1:return stationChain(line);default:return Boolean.TRUE;}}
    @Override public boolean isCellEditable(int row,int column){return column==2;}
    int stationCount(LineDTO line){return line.stationIds==null?0:line.stationIds.length;}
    int busCount(String lineId){int count=0;for(BusDTO bus:buses)if(lineId!=null&&lineId.equals(bus.lineId))count++;return count;}
    private String stationChain(LineDTO line){if(line.stationIds==null||line.stationIds.length==0)return "—";List<String> names=new ArrayList<String>();for(String id:line.stationIds){String name=null;for(StationDTO station:stations)if(station.id.equals(id)){name=station.name;break;}names.add(name==null||name.trim().isEmpty()?"—":name);}return join(names," · ");}
    private static List<LineDTO> copy(LineDTO[] values){List<LineDTO> result=new ArrayList<LineDTO>();if(values!=null)Collections.addAll(result,values);return result;}
    private static List<StationDTO> copy(StationDTO[] values){List<StationDTO> result=new ArrayList<StationDTO>();if(values!=null)Collections.addAll(result,values);return result;}
    private static List<BusDTO> copy(BusDTO[] values){List<BusDTO> result=new ArrayList<BusDTO>();if(values!=null)Collections.addAll(result,values);return result;}
    private static String join(List<String> values,String delimiter){StringBuilder b=new StringBuilder();for(String value:values){if(b.length()>0)b.append(delimiter);b.append(value);}return b.toString();}
}

final class StationTableModel extends AbstractTableModel {
    private static final String[] COLUMNS={"Station","Coordinates","Lines","Actions"};
    private List<StationDTO> rows=Collections.emptyList(); private List<LineDTO> lines=Collections.emptyList();
    void setRows(StationDTO[] values,LineDTO[] lineData){rows=copy(values);lines=copy(lineData);fireTableDataChanged();}
    StationDTO getRow(int index){return rows.get(index);}
    @Override public int getRowCount(){return rows.size();}
    @Override public int getColumnCount(){return COLUMNS.length;}
    @Override public String getColumnName(int column){return COLUMNS[column];}
    @Override public Object getValueAt(int row,int column){StationDTO station=rows.get(row);switch(column){case 0:return station.name;case 1:return String.format(Locale.ROOT,"(%.1f, %.1f)",station.x,station.y);case 2:List<String> ids=associatedLineIds(station.id);return ids.isEmpty()?"—":join(ids,", ");default:return Boolean.TRUE;}}
    @Override public boolean isCellEditable(int row,int column){return column==3;}
    private List<String> associatedLineIds(String stationId){List<String> ids=new ArrayList<String>();for(LineDTO line:lines)if(line.stationIds!=null)for(String id:line.stationIds)if(stationId.equals(id)){ids.add(line.id);break;}return ids;}
    private static String join(List<String> values,String delimiter){StringBuilder b=new StringBuilder();for(String value:values){if(b.length()>0)b.append(delimiter);b.append(value);}return b.toString();}
    private static List<StationDTO> copy(StationDTO[] values){List<StationDTO> result=new ArrayList<StationDTO>();if(values!=null)Collections.addAll(result,values);return result;}
    private static List<LineDTO> copy(LineDTO[] values){List<LineDTO> result=new ArrayList<LineDTO>();if(values!=null)Collections.addAll(result,values);return result;}
}
