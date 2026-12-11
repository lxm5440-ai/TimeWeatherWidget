package com.xlm.timeweather;
import android.app.Activity;import android.content.*;import android.content.pm.PackageManager;import android.location.*;import android.os.Bundle;import android.widget.*;import java.util.*;
public class MainActivity extends Activity{
 EditText e; TextView status;
 protected void onCreate(Bundle b){super.onCreate(b);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(48,64,48,48);
  TextView t=new TextView(this);t.setText("时间天气小组件");t.setTextSize(26);root.addView(t);
  status=new TextView(this);status.setText("\n"+sourceText()+"\n长按桌面 → 小组件 → 时间天气拖出。\n");status.setTextSize(16);root.addView(status);
  e=new EditText(this);e.setHint("手动城市，如：罗甸县（留空用定位）");e.setText(getSharedPreferences("w",0).getString("manual",""));root.addView(e);
  Button loc=new Button(this);loc.setText("授权定位并刷新");loc.setOnClickListener(v->{
    getSharedPreferences("w",0).edit().putString("manual",e.getText().toString().trim()).apply();
    if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)locate();
    else requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},1);
  });root.addView(loc);
  Button save=new Button(this);save.setText("保存城市并刷新");save.setOnClickListener(v->{String m=e.getText().toString().trim();getSharedPreferences("w",0).edit().putString("manual",m).apply();status.setText("\n"+(m.length()>0?"手动城市："+m+"（非定位）":"已清空手动城市，将用定位/默认")+"\n");WeatherWidget.refreshAll(this);Toast.makeText(this,"已刷新",Toast.LENGTH_SHORT).show();});root.addView(save);
  setContentView(root);
  if(checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED)locate();
 }
 void locate(){
  status.setText("\n正在定位…\n");
  LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);
  Location best=WeatherWidget.lastLocation(this);
  if(best!=null)saveLoc(best,true);
  try{
   LocationListener ll=new LocationListener(){
    public void onLocationChanged(Location l){saveLoc(l,false);try{lm.removeUpdates(this);}catch(Exception ignored){}}
    public void onProviderDisabled(String p){}
    public void onProviderEnabled(String p){}
    public void onStatusChanged(String p,int s,Bundle b){}
   };
   for(String prov:lm.getProviders(true)){try{lm.requestLocationUpdates(prov,0,0,ll);}catch(Exception ignored){}}
   new android.os.Handler(getMainLooper()).postDelayed(()->{try{lm.removeUpdates(ll);}catch(Exception ignored){}if(!located){status.setText("\n定位未成功：小组件显示的是默认罗甸县（兜底固定地名，非定位结果）。\n可手动填城市，或到开阔处重试。\n");}WeatherWidget.refreshAll(this);},8000);
  }catch(Exception ex){WeatherWidget.refreshAll(this);}
 }
 boolean located=false;
 void saveLoc(Location l,boolean lastKnown){located=true;
  String city=WeatherWidget.cityName(this,l.getLatitude(),l.getLongitude());
  SharedPreferences.Editor ed=getSharedPreferences("w",0).edit().putString("source","located").putFloat("loc_lat",(float)l.getLatitude()).putFloat("loc_lon",(float)l.getLongitude());
  if(city.length()>0)ed.putString("loc_city",city);
  ed.apply();
  status.setText("\n"+(lastKnown?"上次定位":"定位成功")+"："+(city.length()>0?city:"已获取坐标")+"（真实定位，非默认）\n小组件已刷新。\n");
  WeatherWidget.refreshAll(this);
 }
 String sourceText(){SharedPreferences p=getSharedPreferences("w",0);String m=p.getString("manual","");
  if(m.length()>0)return "当前来源：手动城市 "+m+"（非定位）";
  if("located".equals(p.getString("source","")))return "当前来源：真实定位 "+p.getString("loc_city","");
  return "当前来源：默认罗甸县（兜底固定地名，还没定位成功过）";}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);
  if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)locate();
  else{status.setText("\n未授权定位：小组件用默认罗甸县（兜底固定地名）。\n");WeatherWidget.refreshAll(this);}
 }
}
