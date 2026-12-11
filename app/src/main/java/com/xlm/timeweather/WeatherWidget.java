package com.xlm.timeweather;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.location.*;
import android.widget.RemoteViews;
import org.json.JSONObject;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
public class WeatherWidget extends AppWidgetProvider{
 public void onUpdate(Context c,AppWidgetManager m,int[] ids){refresh(c,m,ids);}
 public void onReceive(Context c,Intent i){super.onReceive(c,i);if("com.xlm.timeweather.REFRESH".equals(i.getAction())){AppWidgetManager m=AppWidgetManager.getInstance(c);refresh(c,m,m.getAppWidgetIds(new ComponentName(c,WeatherWidget.class)));}}
 static void refreshAll(Context c){Intent i=new Intent(c,WeatherWidget.class);i.setAction("com.xlm.timeweather.REFRESH");c.sendBroadcast(i);}
 private void refresh(Context c,AppWidgetManager m,int[] ids){
  final PendingResult pr=goAsync();
  new Thread(()->{try{
   SharedPreferences p=c.getSharedPreferences("w",0);
   String city=p.getString("city",""),manual=p.getString("manual","");
   double lat=p.getFloat("lat",0),lon=p.getFloat("lon",0);
   if(manual.length()>0){double[] g=geocode(manual);if(g!=null){lat=g[0];lon=g[1];city=manual;}}
   else{
    Location loc=lastLocation(c);
    if(loc!=null){lat=loc.getLatitude();lon=loc.getLongitude();String cn=cityName(c,lat,lon);if(cn.length()>0)city=cn;}
   }
   String text=p.getString("cache","点我刷新天气");
   if(lat!=0||lon!=0){
    String url="https://api.open-meteo.com/v1/forecast?latitude="+lat+"&longitude="+lon+"&current=temperature_2m,weather_code&timezone=Asia%2FShanghai";
    JSONObject cur=new JSONObject(get(url)).getJSONObject("current");
    int t=(int)Math.round(cur.getDouble("temperature_2m"));int code=cur.getInt("weather_code");
    text=(city.length()>0?city+" · ":"")+t+"°C "+desc(code);
    p.edit().putString("cache",text).putString("city",city).putFloat("lat",(float)lat).putFloat("lon",(float)lon).apply();
   }else if(city.length()==0)text="打开应用授权定位";
   String date=new SimpleDateFormat("M月d日 EEEE",Locale.CHINA).format(new Date());
   for(int id:ids){RemoteViews v=new RemoteViews(c.getPackageName(),R.layout.widget);v.setTextViewText(R.id.date,date);v.setTextViewText(R.id.weather,text);
    Intent ri=new Intent(c,WeatherWidget.class);ri.setAction("com.xlm.timeweather.REFRESH");
    v.setOnClickPendingIntent(R.id.root,PendingIntent.getBroadcast(c,id,ri,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
    m.updateAppWidget(id,v);}
  }catch(Exception e){}finally{pr.finish();}}).start();
 }
 static Location lastLocation(Context c){
  if(c.checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)!=PackageManager.PERMISSION_GRANTED)return null;
  LocationManager lm=(LocationManager)c.getSystemService(Context.LOCATION_SERVICE);Location best=null;
  for(String prov:lm.getProviders(true)){try{Location l=lm.getLastKnownLocation(prov);if(l!=null&&(best==null||l.getTime()>best.getTime()))best=l;}catch(Exception ignored){}}
  return best;
 }
 static String cityName(Context c,double lat,double lon){try{List<Address> a=new Geocoder(c,Locale.CHINA).getFromLocation(lat,lon,1);if(a!=null&&!a.isEmpty()){Address x=a.get(0);String s=x.getLocality();if(s==null)s=x.getSubAdminArea();if(s==null)s=x.getAdminArea();return s==null?"":s;}}catch(Exception ignored){}return "";}
 static double[] geocode(String name){try{String n=name.replaceAll("[市区县]$","");String u="https://geocoding-api.open-meteo.com/v1/search?name="+URLEncoder.encode(n,"UTF-8")+"&count=1&language=zh&format=json";JSONObject o=new JSONObject(get(u));if(o.has("results")){JSONObject r=o.getJSONArray("results").getJSONObject(0);return new double[]{r.getDouble("latitude"),r.getDouble("longitude")};}}catch(Exception ignored){}return null;}
 static String get(String u)throws Exception{HttpURLConnection h=(HttpURLConnection)new URL(u).openConnection();h.setConnectTimeout(8000);h.setReadTimeout(8000);h.setRequestProperty("User-Agent","TimeWeatherWidget/1.0");BufferedReader r=new BufferedReader(new InputStreamReader(h.getInputStream(),"UTF-8"));StringBuilder s=new StringBuilder();String l;while((l=r.readLine())!=null)s.append(l);return s.toString();}
 static String desc(int c){if(c==0)return "晴";if(c<=2)return "多云";if(c==3)return "阴";if(c==45||c==48)return "雾";if(c>=51&&c<=57)return "毛毛雨";if(c>=61&&c<=67)return "雨";if(c>=71&&c<=77)return "雪";if(c>=80&&c<=82)return "阵雨";if(c>=85&&c<=86)return "阵雪";if(c>=95)return "雷雨";return "天气";}
}
