package ir.varizban.app;

import android.content.Context;
import java.io.File;
import java.net.URL;

final class RouteStateChecks {
    static void run(String origin,int port,File core)throws Exception{
        Context app=new Context();XCore.testBinary=core;
        String dest=new URL(origin).getAuthority();
        XRoutes.Profiles p=new XRoutes.Profiles(app);
        p.list.add(new XRoutes.Item("one","one",XChecks.profile(port).outbound.toString()));
        p.list.add(new XRoutes.Item("two","two",XChecks.profile(port).outbound.toString()));
        p.active="two";p.save(app);
        XChecks.ok(!XRoutes.enabled(app)&&new XRoutes.Profiles(app).active.equals("two"));
        app.cm.network.available=false;
        try{XRoutes.connect(app,dest,true,XRoutes.generation(),null);throw new AssertionError();}
        catch(XEngine.Failure expected){XChecks.ok(!XRoutes.enabled(app)&&XRoutes.running.isEmpty());}
        app.cm.network.available=true;app.vpn=true;
        try{XRoutes.connect(app,dest,true,XRoutes.generation(),null);throw new AssertionError();}
        catch(XEngine.Failure expected){XChecks.ok(!XRoutes.enabled(app)&&XRoutes.running.isEmpty());}
        app.vpn=false;
        XChecks.ok(XRoutes.connect(app,dest,true,XRoutes.generation(),null)>0);
        XChecks.ok(XRoutes.enabled(app)&&XRoutes.running.isEmpty());
        XChecks.ok(XRoutes.connect(app,dest,false,XRoutes.generation(),p.list.get(0).raw)>0);
        XChecks.ok(new XRoutes.Profiles(app).active.equals("two"));
        try{p.save(app);throw new AssertionError();}catch(XEngine.Failure expected){}
        XRoutes.disconnect(app);
        XChecks.ok(!XRoutes.enabled(app)&&XRoutes.running.isEmpty()&&new XRoutes.Profiles(app).list.size()==2);
        p.list.remove(1);p.save(app);XChecks.ok(new XRoutes.Profiles(app).active.equals("one"));
        System.out.println("PASS route state: simulated offline/VPN, real TLS activation and ping without reselection, disconnect, CRUD.");
    }
}
