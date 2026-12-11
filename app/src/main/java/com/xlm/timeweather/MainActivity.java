package com.xlm.timeweather;
import android.app.Activity;import android.content.*;import android.content.pm.PackageManager;import android.location.LocationManager;import android.os.Bundle;import android.provider.Settings;import android.widget.*;
public class MainActivity extends Activity{
 EditText e; TextView status;
 boolean hasPerm(){
  return checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED
      || checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;
 }
 protected void onCreate(Bundle b){super.onCreate(b);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(48,64,48,48);
  TextView t=new TextView(this);t.setText("时间天气小组件");t.setTextSize(26);root.addView(t);
  status=new TextView(this);status.setText("\n"+sourceText()+"\n长按桌面 → 小组件 → 时间天气拖出。\n");status.setTextSize(16);root.addView(status);
  e=new EditText(this);e.setHint("手动城市，如：罗甸县（留空用定位）");e.setText(getSharedPreferences("w",0).getString("manual",""));root.addView(e);
  Button loc=new Button(this);loc.setText("定位并刷新");loc.setOnClickListener(v->{
    getSharedPreferences("w",0).edit().putString("manual",e.getText().toString().trim()).apply();
    if(hasPerm())locate();
    else requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},1);
  });root.addView(loc);
  Button save=new Button(this);save.setText("保存城市并刷新");save.setOnClickListener(v->{String m=e.getText().toString().trim();getSharedPreferences("w",0).edit().putString("manual",m).apply();status.setText("\n"+(m.length()>0?"手动城市："+m+"（非定位）":"已清空手动城市，将用定位")+"\n");WeatherWidget.refreshAll(this);Toast.makeText(this,"已刷新",Toast.LENGTH_SHORT).show();});root.addView(save);
  Button set=new Button(this);set.setText("打开定位设置");set.setOnClickListener(v->{
    try{startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));}catch(Exception ignored){}
  });root.addView(set);
  TextView tip=new TextView(this);
  tip.setText("\n定位小贴士：开着 WiFi(不用连上)定位快很多；系统定位里开「WiFi扫描/蓝牙扫描」和「定位精确度」；室内靠 WiFi/基站，室外 GPS 更准。\n开着 Clash 时 IP 定位可能被节点带偏，程序会自动作废外地结果；城市基本不变的话，直接手动填城市最稳，不用关 Clash。");
  tip.setTextSize(14);root.addView(tip);
  setContentView(root);
  if(hasPerm())locate();
 }
 void locate(){
  LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);
  if(lm!=null&&android.os.Build.VERSION.SDK_INT>=28&&!lm.isLocationEnabled()){
   status.setText("\n系统定位总开关没开！点下面「打开定位设置」打开它，再回来定位。\n");
   return;
  }
  status.setText("\n正在定位…\n");
  Locator.locate(this,(r,done,note)->{
   if(r==null){
    if(done)status.setText("\n定位失败："+note+"\n小组件暂用默认罗甸县。可手动填城市，或开 WiFi 后重试。\n");
    return;
   }
   // 地名解析放子线程，避免卡界面
   new Thread(()->{
    String city=r.cityHint.length()>0?r.cityHint:Locator.cityName(this,r.lat,r.lon);
    boolean ip=r.source.startsWith("IP");
    if(ip)Locator.saveIp(this,r,city);else Locator.save(this,r,city);
    runOnUiThread(()->{
     status.setText("\n"+(city.length()>0?city:"已获取坐标")+"\n"+note+(done?"\n小组件已刷新。":"")+"\n");
     WeatherWidget.refreshAll(this);
    });
   }).start();
  });
 }
 String sourceText(){SharedPreferences p=getSharedPreferences("w",0);String m=p.getString("manual","");
  if(m.length()>0)return "当前来源：手动城市 "+m+"（非定位）";
  if("located".equals(p.getString("source","")))return "当前来源：真实定位 "+p.getString("loc_city","");
  return "当前来源：默认罗甸县（还没定位成功过）";}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);
  boolean ok=false;for(int x:g)if(x==PackageManager.PERMISSION_GRANTED)ok=true;
  if(ok)locate();
  else{status.setText("\n未授权定位：小组件只能用默认/IP定位。\n");WeatherWidget.refreshAll(this);}
 }
}
