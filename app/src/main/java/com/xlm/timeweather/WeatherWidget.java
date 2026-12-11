package com.xlm.timeweather;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.icu.util.ChineseCalendar;
import android.location.*;
import android.widget.RemoteViews;
import org.json.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
public class WeatherWidget extends AppWidgetProvider{
 static final double DEF_LAT=25.43, DEF_LON=106.75;
 static final String DEF_CITY="罗甸县";
 public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c,m,ids);}
 public void onReceive(Context c,Intent i){super.onReceive(c,i);if("com.xlm.timeweather.REFRESH".equals(i.getAction())){AppWidgetManager m=AppWidgetManager.getInstance(c);refresh(c,m,m.getAppWidgetIds(new ComponentName(c,WeatherWidget.class)));}}
 static void refreshAll(Context c){Intent i=new Intent(c,WeatherWidget.class);i.setAction("com.xlm.timeweather.REFRESH");c.sendBroadcast(i);}
 private void refresh(Context c,AppWidgetManager m,int[] ids){
  final PendingResult pr=goAsync();
  new Thread(()->{
   String city=DEF_CITY,icon="☁️",temp="--°",desc="刷新中";
   String[] days={"--","--","--"};
   try{
    SharedPreferences p=c.getSharedPreferences("w",0);
    String manual=p.getString("manual","");
    double lat=p.getFloat("lat",0),lon=p.getFloat("lon",0);
    city=p.getString("city",DEF_CITY);
    if(manual.length()>0){double[] g=geocode(manual);if(g!=null){lat=g[0];lon=g[1];city=manual;}}
    else{
     Location loc=lastLocation(c);
     if(loc!=null){lat=loc.getLatitude();lon=loc.getLongitude();String cn=cityName(c,lat,lon);if(cn.length()>0)city=cn;}
    }
    if(lat==0&&lon==0){lat=DEF_LAT;lon=DEF_LON;city=DEF_CITY;}
    String url="https://api.open-meteo.com/v1/forecast?latitude="+lat+"&longitude="+lon+"&current=temperature_2m,weather_code&daily=weather_code,temperature_2m_max,temperature_2m_min&forecast_days=4&timezone=Asia%2FShanghai";
    JSONObject o=new JSONObject(get(url));
    JSONObject cur=o.getJSONObject("current");
    int t=(int)Math.round(cur.getDouble("temperature_2m"));int code=cur.getInt("weather_code");
    JSONObject d=o.getJSONObject("daily");
    JSONArray times=d.getJSONArray("time"),codes=d.getJSONArray("weather_code"),maxs=d.getJSONArray("temperature_2m_max"),mins=d.getJSONArray("temperature_2m_min");
    int lo=(int)Math.round(mins.getDouble(0)),hi=(int)Math.round(maxs.getDouble(0));
    icon=icon(code);desc=desc(code);temp=t+"°  "+lo+"°/"+hi+"°";
    for(int i=1;i<4&&i<times.length();i++){
     String ds=times.getString(i).substring(5).replace("-","/");
     days[i-1]=icon(codes.getInt(i))+" "+ds+"\n"+(int)Math.round(mins.getDouble(i))+"°/"+(int)Math.round(maxs.getDouble(i))+"°";
    }
    p.edit().putString("city",city).putFloat("lat",(float)lat).putFloat("lon",(float)lon).apply();
   }catch(Exception e){desc="点我刷新";}
   String date=new SimpleDateFormat("M/d  EEEE",Locale.CHINA).format(new Date())+"  "+lunar();
   for(int id:ids){RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);
    v.setTextViewText(R.id.date,date);
    v.setTextViewText(R.id.city,"📍 "+city);
    v.setTextViewText(R.id.icon,icon);
    v.setTextViewText(R.id.temp,temp);
    v.setTextViewText(R.id.desc,desc);
    v.setTextViewText(R.id.day1,days[0]);v.setTextViewText(R.id.day2,days[1]);v.setTextViewText(R.id.day3,days[2]);
    Intent ri=new Intent(c,WeatherWidget.class);ri.setAction("com.xlm.timeweather.REFRESH");
    v.setOnClickPendingIntent(R.id.root,PendingIntent.getBroadcast(c,id,ri,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
    m.updateAppWidget(id,v);}
   pr.finish();
  }).start();
 }
 static String lunar(){
  try{ChineseCalendar cc=new ChineseCalendar();cc.setTime(new Date());
   String[] months={"正月","二月","三月","四月","五月","六月","七月","八月","九月","十月","冬月","腊月"};
   String[] days={"初一","初二","初三","初四","初五","初六","初七","初八","初九","初十","十一","十二","十三","十四","十五","十六","十七","十八","十九","二十","廿一","廿二","廿三","廿四","廿五","廿六","廿七","廿八","廿九","三十"};
   int mo=cc.get(ChineseCalendar.MONTH),da=cc.get(ChineseCalendar.DAY_OF_MONTH);
   boolean leap=cc.get(ChineseCalendar.IS_LEAP_MONTH)==1;
   return (leap?"闰":"")+months[Math.max(0,Math.min(11,mo))]+days[Math.max(0,Math.min(29,da-1))];
  }catch(Exception e){return "";}
 }
 static Location lastLocation(Context c){
  if(c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED
   &&c.checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return null;
  LocationManager lm=(LocationManager)c.getSystemService(Context.LOCATION_SERVICE);Location best=null;
  for(String prov:lm.getAllProviders()){try{Location l=lm.getLastKnownLocation(prov);if(l!=null&&(best==null||l.getTime()>best.getTime()))best=l;}catch(Exception ignored){}}
  return best;
 }
 static String cityName(Context c,double lat,double lon){try{List<Address> a=new Geocoder(c,Locale.CHINA).getFromLocation(lat,lon,1);if(a!=null&&!a.isEmpty()){Address x=a.get(0);String s=x.getSubLocality();if(s==null)s=x.getLocality();if(s==null)s=x.getSubAdminArea();if(s==null)s=x.getAdminArea();return s==null?"":s;}}catch(Exception ignored){}return "";}
 static double[] geocode(String name){try{String n=name.replaceAll("[市区县]$","");String u="https://geocoding-api.open-meteo.com/v1/search?name="+URLEncoder.encode(n,"UTF-8")+"&count=1&language=zh&format=json";JSONObject o=new JSONObject(get(u));if(o.has("results")){JSONObject r=o.getJSONArray("results").getJSONObject(0);return new double[]{r.getDouble("latitude"),r.getDouble("longitude")};}}catch(Exception ignored){}return null;}
 static String get(String u)throws Exception{HttpURLConnection h=(HttpURLConnection)new URL(u).openConnection();h.setConnectTimeout(8000);h.setReadTimeout(8000);h.setRequestProperty("User-Agent","TimeWeatherWidget/1.1");BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"));StringBuilder s=new StringBuilder();String l;while((l=r.readLine())!=null)s.append(l);return s.toString();}
 static String desc(int c){if(c==0)return "晴";if(c<=2)return "多云";if(c==3)return "阴";if(c==45||c==48)return "雾";if(c>=51&&c<=57)return "毛毛雨";if(c>=61&&c<=67)return "雨";if(c>=71&&c<=77)return "雪";if(c>=80&&c<=82)return "阵雨";if(c>=85&&c<=86)return "阵雪";if(c>=95)return "雷雨";return "天气";}
 static String icon(int c){if(c==0)return "☀️";if(c<=2)return "⛅";if(c==3)return "☁️";if(c==45||c==48)return "🌫️";if(c>=51&&c<=67)return "🌧️";if(c>=71&&c<=77)return "❄️";if(c>=80&&c<=82)return "🌦️";if(c>=85&&c<=86)return "🌨️";if(c>=95)return "⛈️";return "☁️";}
}
