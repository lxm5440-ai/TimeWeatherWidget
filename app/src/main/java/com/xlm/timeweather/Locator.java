package com.xlm.timeweather;
import android.annotation.SuppressLint;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.net.*;
import android.os.*;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;

/**
 * 融合定位：学天气类 App 的标准做法——
 * 1) 缓存秒开：所有 provider 的 lastKnown + 本地缓存按「精度+年龄」评分，先显示；
 * 2) 并行竞速：系统 fused/network/gps/passive 融合定位(WiFi/基站/GPS) 同时请求，
 *    不再首个回调就停，而是收集候选、评分，够准就提前结束；
 * 3) IP 兜底：4 秒还没像样结果且不在 VPN 下时用 IP 城市级定位(临时的，不覆盖真实定位缓存)；
 * 4) 逆地理：坐标->地名走系统 Geocoder，失败走 BigDataCloud 免 key 接口，地名按坐标缓存。
 * 天气只需要城市级：精度 <=3km 已足够，<=500m 立即定稿。
 */
public class Locator{
 public static class Result{
  public double lat,lon,acc; public long time; public String source="",cityHint="";
  Result(double la,double lo,double ac,long t,String s){lat=la;lon=lo;acc=ac;time=t;source=s;}
  public long ageMs(){return Math.max(0,System.currentTimeMillis()-time);}
 }
 public interface Cb{void onUpdate(Result r,boolean done,String note);}

 static boolean hasPerm(Context c){
  return c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
      || c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
 }
 static boolean valid(Location l){
  return l!=null && !(l.getLatitude()==0&&l.getLongitude()==0)
      && Math.abs(l.getLatitude())<=90 && Math.abs(l.getLongitude())<=180;
 }
 /** 评分越小越好：精度为主，年龄折算成米(每分钟+150m)，无精度按 5km 算 */
 static double score(Result r){
  double acc=r.acc>0?r.acc:5000;
  return acc + (r.ageMs()/60000.0)*150;
 }
 static Result fromLoc(Location l,String src){
  if(!valid(l))return null;
  String p=l.getProvider()!=null?l.getProvider():src;
  return new Result(l.getLatitude(),l.getLongitude(),l.hasAccuracy()?l.getAccuracy():0,
      l.getTime()>0?l.getTime():System.currentTimeMillis(),src+"·"+p);
 }

 /** 同步取最佳缓存：各 provider lastKnown 与本地保存的定位一起评分，不再只看最新 */
 @SuppressLint("MissingPermission")
 public static Result bestCached(Context c){
  Result best=null;
  if(hasPerm(c)){
   try{
    LocationManager lm=(LocationManager)c.getSystemService(Context.LOCATION_SERVICE);
    for(String prov:lm.getAllProviders()){
     try{Result r=fromLoc(lm.getLastKnownLocation(prov),"缓存");if(r!=null&&(best==null||score(r)<score(best)))best=r;}catch(Exception ignored){}
    }
   }catch(Exception ignored){}
  }
  SharedPreferences p=c.getSharedPreferences("w",0);
  // IP 定位缓存(24h内)也算候选：Clash 开着时 IP 兜底会被拒，
  // 没有这层缓存，小组件每次刷新都会掉回默认城市。
  if(best==null&&p.getLong("ip_time",0)>0
      &&System.currentTimeMillis()-p.getLong("ip_time",0)<24*3600*1000L){
   try{
    double la=Double.parseDouble(p.getString("ip_lat_s","0")),lo=Double.parseDouble(p.getString("ip_lon_s","0"));
    if(la!=0&&lo!=0){
     Result r=new Result(la,lo,20000,p.getLong("ip_time",0),"IP定位·缓存");
     r.cityHint=p.getString("ip_city","");
     best=r;
    }
   }catch(Exception ignored){}
  }
  if("located".equals(p.getString("source",""))){
   try{
    double la=Double.parseDouble(p.getString("loc_lat_s","0")),lo=Double.parseDouble(p.getString("loc_lon_s","0"));
    if(la==0){la=p.getFloat("loc_lat",0);lo=p.getFloat("loc_lon",0);}
    if(la!=0&&lo!=0){
     Result r=new Result(la,lo,p.getFloat("loc_acc",0),p.getLong("loc_time",0),"上次定位");
     r.cityHint=p.getString("loc_city","");
     if(best==null||score(r)<score(best))best=r;
    }
   }catch(Exception ignored){}
  }
  return best;
 }

 public static void save(Context c,Result r,String city){
  SharedPreferences.Editor e=c.getSharedPreferences("w",0).edit()
   .putString("source","located")
   .putString("loc_lat_s",String.valueOf(r.lat)).putString("loc_lon_s",String.valueOf(r.lon))
   .putFloat("loc_lat",(float)r.lat).putFloat("loc_lon",(float)r.lon)
   .putFloat("loc_acc",(float)r.acc).putLong("loc_time",r.time);
  if(city!=null&&city.length()>0)e.putString("loc_city",city);
  e.apply();
 }

 static boolean onVpn(Context c){
  try{
   ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
   Network n=cm.getActiveNetwork();if(n==null)return false;
   NetworkCapabilities cap=cm.getNetworkCapabilities(n);
   return cap!=null&&cap.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
  }catch(Exception e){return false;}
 }

 /** 保存 IP 定位结果作兜底缓存(与真实定位分开存，不冒充真实定位)。 */
 public static void saveIp(Context c,Result r,String city){
  SharedPreferences.Editor e=c.getSharedPreferences("w",0).edit()
   .putString("ip_lat_s",String.valueOf(r.lat)).putString("ip_lon_s",String.valueOf(r.lon))
   .putLong("ip_time",r.time);
  if(city!=null&&city.length()>0)e.putString("ip_city",city);
  e.apply();
 }

 /** IP 城市级定位(同步，须在子线程)。
  *  Clash 规则模式下国内请求可能直连、国外请求走节点，所以不再见 VPN 就放弃，
  *  而是查完看出口国家：不是 CN 说明走了代理节点(如新加坡)，结果作废；
  *  是 CN 说明直连，结果可信。 */
 public static Result ipLocate(Context c){
  try{
   JSONObject o=new JSONObject(http("http://ip-api.com/json/?lang=zh-CN&fields=status,countryCode,city,regionName,lat,lon",3500));
   if("success".equals(o.optString("status"))&&"CN".equals(o.optString("countryCode"))){
    Result r=new Result(o.getDouble("lat"),o.getDouble("lon"),20000,System.currentTimeMillis(),"IP定位");
    r.cityHint=o.optString("city");return r;
   }
  }catch(Exception ignored){}
  try{
   JSONObject o=new JSONObject(http("https://ipwho.is/?lang=zh",3500));
   if(o.optBoolean("success")&&"CN".equals(o.optString("country_code"))){
    Result r=new Result(o.getDouble("latitude"),o.getDouble("longitude"),20000,System.currentTimeMillis(),"IP定位");
    r.cityHint=o.optString("city");return r;
   }
  }catch(Exception ignored){}
  return null;
 }

 /** 完整定位流程(前台调用)：缓存秒开 -> 融合竞速 -> IP 兜底。回调可能多次，最后一次 done=true。 */
 @SuppressLint("MissingPermission")
 public static void locate(final Context ctx,final Cb cb){
  final Context c=ctx.getApplicationContext();
  final Handler main=new Handler(Looper.getMainLooper());
  final long start=System.currentTimeMillis();
  final AtomicReference<Result> best=new AtomicReference<>();
  final AtomicBoolean done=new AtomicBoolean(false);
  final List<Runnable> cleanups=Collections.synchronizedList(new ArrayList<>());

  final java.util.function.Consumer<Result> consider=r->{
   if(r==null||done.get())return;
   synchronized(best){
    Result cur=best.get();
    if(cur==null||score(r)<score(cur))best.set(r);else return;
   }
   Result b=best.get();
   boolean fresh=b.ageMs()<2*60*1000;
   // 够准就提前定稿：<=500m 立即；<=3km 且已竞速 2.5 秒(给更准的留点机会)
   if(fresh&&b.acc>0&&b.acc<=500){finish(c,cb,main,best,done,cleanups,start,"融合定位成功");}
   else if(fresh&&b.acc>0&&b.acc<=3000&&System.currentTimeMillis()-start>2500){finish(c,cb,main,best,done,cleanups,start,"融合定位成功");}
   else main.post(()->cb.onUpdate(b,false,"正在融合定位(WiFi/基站/GPS)…当前精度约"+fmtAcc(b)));
  };

  // 1) 缓存秒开
  Result cached=bestCached(c);
  if(cached!=null){
   best.set(cached);
   main.post(()->cb.onUpdate(cached,false,"已用缓存定位，正在刷新更准的位置…"));
   if(cached.ageMs()<5*60*1000&&cached.acc>0&&cached.acc<=1000){
    // 缓存又新又准，不必再折腾
    finish(c,cb,main,best,done,cleanups,start,"缓存定位(新鲜)");
    return;
   }
  }
  if(!hasPerm(c)){finish(c,cb,main,best,done,cleanups,start,"未授权定位");return;}

  // 2) 系统融合 provider 并行竞速：fused(API31+,WiFi/基站/GPS融合)/network(WiFi+基站)/gps/passive
  try{
   LocationManager lm=(LocationManager)c.getSystemService(Context.LOCATION_SERVICE);
   List<String> provs=new ArrayList<>();
   if(Build.VERSION.SDK_INT>=31)provs.add(LocationManager.FUSED_PROVIDER);
   provs.add(LocationManager.NETWORK_PROVIDER);
   provs.add(LocationManager.GPS_PROVIDER);
   provs.add(LocationManager.PASSIVE_PROVIDER);
   android.location.LocationListener ll=new android.location.LocationListener(){
    public void onLocationChanged(Location l){consider.accept(fromLoc(l,"系统定位"));}
    public void onProviderDisabled(String p){}
    public void onProviderEnabled(String p){}
    public void onStatusChanged(String p,int s,Bundle b){}
   };
   for(String prov:provs){
    try{
     if(!lm.isProviderEnabled(prov))continue;
     lm.requestLocationUpdates(prov,0,0,ll,Looper.getMainLooper());
     if(Build.VERSION.SDK_INT>=30){
      CancellationSignal cs=new CancellationSignal();
      cleanups.add(cs::cancel);
      lm.getCurrentLocation(prov,cs,r->main.post(r),l->consider.accept(fromLoc(l,"系统定位")));
     }
    }catch(Exception ignored){}
   }
   cleanups.add(()->{try{lm.removeUpdates(ll);}catch(Exception ignored){}});
  }catch(Exception ignored){}

  // 3) 4 秒还没像样结果 -> IP 兜底(仅临时显示，不覆盖真实缓存)
  main.postDelayed(()->{
   if(done.get())return;
   Result b=best.get();
   if(b!=null&&b.ageMs()<10*60*1000&&b.acc>0&&b.acc<=10000)return;
   new Thread(()->{
    Result ip=ipLocate(c);
    if(ip!=null&&!done.get()){
     synchronized(best){Result cur=best.get();if(cur==null||score(ip)<score(cur))best.set(ip);}
     main.post(()->cb.onUpdate(best.get(),false,"系统定位较慢，先用IP城市定位…"));
    }
   }).start();
  },4000);

  // 4) 12 秒定稿，取竞速中最好的
  main.postDelayed(()->finish(c,cb,main,best,done,cleanups,start,null),12000);
 }

 static void finish(Context c,Cb cb,Handler main,AtomicReference<Result> best,AtomicBoolean done,
                    List<Runnable> cleanups,long start,String note){
  if(!done.compareAndSet(false,true))return;
  for(Runnable r:cleanups){try{r.run();}catch(Exception ignored){}}
  Result b=best.get();
  long secs=Math.max(0,(System.currentTimeMillis()-start)/1000);
  String n=note!=null?note:(b==null?"定位失败":(b.source.startsWith("IP")?"仅IP定位":"定位完成"));
  if(b!=null)n=n+" · "+b.source+" · 精度约"+fmtAcc(b)+" · 用时"+secs+"秒";
  final String fn=n;
  main.post(()->cb.onUpdate(b,true,fn));
 }
 static String fmtAcc(Result r){
  if(r.acc<=0)return "未知";
  return r.acc>=1000?String.format(Locale.CHINA,"%.1fkm",r.acc/1000):(int)r.acc+"m";
 }

 /** 坐标->地名(同步，子线程调用)：本地缓存 -> 系统 Geocoder(限时) -> BigDataCloud 免key */
 public static String cityName(Context c,double lat,double lon){
  SharedPreferences p=c.getSharedPreferences("w",0);
  String key=String.format(Locale.US,"%.2f,%.2f",lat,lon);
  String cached=p.getString("city_"+key,"");
  if(cached.length()>0)return cached;
  String city="";
  // 系统 Geocoder 在国内经常慢/空，限时 2.5 秒
  try{
   ExecutorService es=Executors.newSingleThreadExecutor();
   Future<String> f=es.submit(()->{
    List<Address> a=new Geocoder(c,Locale.CHINA).getFromLocation(lat,lon,1);
    if(a!=null&&!a.isEmpty()){
     Address x=a.get(0);
     String s=x.getSubLocality();if(s==null)s=x.getLocality();
     if(s==null)s=x.getSubAdminArea();if(s==null)s=x.getAdminArea();
     return s==null?"":s;
    }
    return "";
   });
   try{city=f.get(2500,TimeUnit.MILLISECONDS);}catch(Exception ignored){f.cancel(true);}
   es.shutdownNow();
  }catch(Exception ignored){}
  if(city.length()==0){
   try{
    JSONObject o=new JSONObject(http("https://api.bigdatacloud.net/data/reverse-geocode-client?latitude="+lat+"&longitude="+lon+"&localityLanguage=zh",4000));
    city=o.optString("locality");
    if(city.length()==0)city=o.optString("city");
    if(city.length()==0)city=o.optString("principalSubdivision");
   }catch(Exception ignored){}
  }
  if(city.length()>0)p.edit().putString("city_"+key,city).apply();
  return city;
 }

 static String http(String u,int timeoutMs)throws Exception{
  HttpURLConnection h=(HttpURLConnection)new URL(u).openConnection();
  h.setConnectTimeout(timeoutMs);h.setReadTimeout(timeoutMs);
  h.setRequestProperty("User-Agent","TimeWeatherWidget/1.3");
  BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"));
  StringBuilder s=new StringBuilder();String l;
  while((l=r.readLine())!=null)s.append(l);
  return s.toString();
 }
}
