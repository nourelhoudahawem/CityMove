package com.citymove.simulator;

import com.citymove.common.config.AppConfig;
import com.citymove.common.model.BusTelemetry;
import com.citymove.common.protocol.TcpResponse;

import java.io.Closeable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Map;
import java.util.function.BiConsumer;

/** Pilote la flotte virtuelle et envoie ses télémétries périodiques. */
public final class BusFleetSimulator implements Closeable {
    public static final int MAX_SIMULATED_BUSES = 6;
    private final List<SimulatedBus> buses;
    private final String host;
    private final int port;
    private final long intervalMillis;
    private final SimulationPace pace;
    private final BiConsumer<SimulatedBus,String> listener;
    private volatile boolean running;
    private volatile boolean paused;
    private volatile boolean tcpConnected;
    private volatile String lastTcpError;
    private long successfulTelemetryMessageCount;
    private long lastSuccessfulTelemetrySendMillis;
    private ScheduledExecutorService executor;

    public BusFleetSimulator(int busCount,String host,int port,long intervalMillis,
                             BiConsumer<SimulatedBus,String> listener) {
        if(busCount<1||busCount>MAX_SIMULATED_BUSES)throw new IllegalArgumentException("Le nombre de bus doit être compris entre 1 et 6 (flotte du DataSeeder).");
        if(host==null||host.trim().isEmpty()||port<1||port>65535||intervalMillis<50L)throw new IllegalArgumentException("Hôte, port ou fréquence de simulation invalide.");
        this.host=host;this.port=port;this.intervalMillis=intervalMillis;this.pace=SimulationPace.NORMAL;this.listener=listener;
        BusRoute[] routes=BusRoute.seededRoutes();List<SimulatedBus> fleet=new ArrayList<SimulatedBus>();
        for(int i=0;i<busCount;i++)fleet.add(new SimulatedBus(routes[i],30.0+(i%3)*3.0));
        this.buses=Collections.unmodifiableList(fleet);
    }
    BusFleetSimulator(List<BusRoute> routes,String host,int port,long intervalMillis,
                      BiConsumer<SimulatedBus,String> listener) {
        this(routes,host,port,intervalMillis,Collections.<String,List<ScheduledTripPlan>>emptyMap(),listener);
    }
    BusFleetSimulator(List<BusRoute> routes,String host,int port,long intervalMillis,
                      Map<String,List<ScheduledTripPlan>> scheduledTrips,
                      BiConsumer<SimulatedBus,String> listener) {
        this(routes, host, port, intervalMillis, scheduledTrips, SimulationPace.NORMAL, listener);
    }
    BusFleetSimulator(List<BusRoute> routes,String host,int port,long intervalMillis,
                      Map<String,List<ScheduledTripPlan>> scheduledTrips, SimulationPace pace,
                      BiConsumer<SimulatedBus,String> listener) {
        if(routes==null||routes.isEmpty()||routes.size()>MAX_SIMULATED_BUSES)throw new IllegalArgumentException("La flotte doit contenir entre 1 et 6 bus.");
        if(host==null||host.trim().isEmpty()||port<1||port>65535||intervalMillis<50L)throw new IllegalArgumentException("Hôte, port ou fréquence de simulation invalide.");
        if (pace == null) throw new IllegalArgumentException("Le mode de simulation est obligatoire.");
        this.host=host;this.port=port;this.intervalMillis=intervalMillis;this.pace=pace;this.listener=listener;
        List<SimulatedBus> fleet=new ArrayList<SimulatedBus>();int i=0;
        for(BusRoute route:routes){List<ScheduledTripPlan> trips=scheduledTrips==null?null:scheduledTrips.get(route.id);fleet.add(new SimulatedBus(route,30.0+(i++%3)*3.0,trips));}
        this.buses=Collections.unmodifiableList(fleet);
    }
    public BusFleetSimulator(int busCount,BiConsumer<SimulatedBus,String> listener){
        this(busCount,AppConfig.TCP_SERVER_HOST,AppConfig.TCP_SERVER_PORT,1000L,listener);
    }
    public List<SimulatedBus> getBuses(){return buses;}
    public synchronized boolean isRunning(){return running;}
    public boolean isPaused(){return paused;}
    public boolean isTcpConnected(){return tcpConnected;}
    public String getLastTcpError(){return lastTcpError;}
    /** Returns fleet-wide successful TCP sends and the time of the latest successful send. */
    public synchronized TelemetryMetrics getTelemetryMetrics(){
        return new TelemetryMetrics(successfulTelemetryMessageCount,lastSuccessfulTelemetrySendMillis);
    }
    public synchronized void pause(){if(running)paused=true;}
    public synchronized void resume(){if(running)paused=false;}
    public synchronized void start(){
        if(running)return;
        final AtomicInteger threadNumber=new AtomicInteger();
        executor=Executors.newScheduledThreadPool(Math.min(4,buses.size()),new ThreadFactory(){
            public Thread newThread(Runnable task){Thread thread=new Thread(task,"citymove-simulator-"+threadNumber.incrementAndGet());thread.setDaemon(true);return thread;}
        });
        running=true;
        for(final SimulatedBus bus:buses)executor.scheduleWithFixedDelay(new Runnable(){
            private long previous=System.nanoTime();
            private SimulatedBus.Step pendingStep;
            public void run(){
                if(!running)return;
                long now=System.nanoTime();long elapsed=Math.max(intervalMillis,TimeUnit.NANOSECONDS.toMillis(now-previous));previous=now;
                elapsed=pace.scaleElapsed(elapsed);
                long wallClockNow=System.currentTimeMillis();
                if (pendingStep == null) {
                    if (!paused) {
                        if (!bus.isTelemetryEnabled()) {
                            bus.advance(elapsed, wallClockNow);
                            for (String event : bus.drainScheduleEvents()) notifyListener(bus, event);
                            notifyListener(bus,"Silence télémétrie simulé");
                            return;
                        }
                        pendingStep = bus.prepareStep(elapsed, wallClockNow);
                    } else if (!bus.isTelemetryEnabled()) {
                        notifyListener(bus,"Silence télémétrie simulé");
                        return;
                    } else {
                        pendingStep = bus.prepareStep(0L, wallClockNow);
                    }
                }
                if (!bus.isTelemetryEnabled()) {
                    notifyListener(bus,"Silence télémétrie simulé · étape conservée en attente");
                    return;
                }
                try {
                    TcpResponse response = new TcpTelemetryClient(host,port).send(pendingStep.telemetry());
                    if (!response.isSuccess()) {
                        tcpConnected = true;
                        lastTcpError = response.getMessage();
                        pendingStep = null;
                        notifyListener(bus,"Télémétrie refusée par le serveur · " + response.getMessage());
                        return;
                    }
                    bus.commit(pendingStep);
                    bus.onTelemetryAcknowledged();
                    pendingStep = null;
                    for (String event : bus.drainScheduleEvents()) notifyListener(bus, event);
                    recordSuccessfulTelemetrySend();
                    tcpConnected=true;lastTcpError=null;notifyListener(bus,"ACK · "+response.getMessage());
                } catch(Exception ex) {
                    tcpConnected=false;lastTcpError=ex.getMessage();
                    notifyListener(bus,"TCP indisponible · télémétrie conservée en attente");
                }
            }
        },0L,intervalMillis,TimeUnit.MILLISECONDS);
    }
    public synchronized void stop(){
        if(!running)return;running=false;paused=false;ScheduledExecutorService active=executor;executor=null;
        if(active!=null){active.shutdownNow();try{active.awaitTermination(2,TimeUnit.SECONDS);}catch(InterruptedException ex){Thread.currentThread().interrupt();}}
    }
    public void close(){stop();}
    private synchronized void recordSuccessfulTelemetrySend(){
        successfulTelemetryMessageCount++;
        lastSuccessfulTelemetrySendMillis=System.currentTimeMillis();
    }
    private void notifyListener(SimulatedBus bus,String message){if(listener!=null)listener.accept(bus,message);}

    /** Immutable, thread-safe snapshot of successful sends made during this fleet run. */
    public static final class TelemetryMetrics {
        private final long successfulMessageCount;
        private final long lastSuccessfulSendMillis;
        private TelemetryMetrics(long count,long timestamp){successfulMessageCount=count;lastSuccessfulSendMillis=timestamp;}
        public long getSuccessfulMessageCount(){return successfulMessageCount;}
        public long getLastSuccessfulSendMillis(){return lastSuccessfulSendMillis;}
    }
}
