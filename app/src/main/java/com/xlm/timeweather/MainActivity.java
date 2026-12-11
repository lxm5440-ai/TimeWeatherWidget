package com.xlm.timeweather;
import android.app.Activity;import android.content.*;import android.os.Bundle;import android.view.*;import android.widget.*;
public class MainActivity extends Activity{
 protected void onCreate(Bundle b){super.onCreate(b);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(48,64,48,48);
  TextView t=new TextView(this);t.setText("时间天气小组件");t.setTextSize(26);root.addView(t);
  TextView h=new TextView(this);h.setText("\n1. 点下面授权定位\n2. 长按桌面空白处 → 小组件 → 时间天气，拖到桌面\n3. 点小组件可刷新天气，每30分钟自动刷新\n\n定位不准时，可在下面填城市名（留空用定位）：");h.setTextSize(16);root.addView(h);
  EditText e=new EditText(this);e.setHint("城市名，如：贵阳");e.setText(getSharedPreferences("w",0).getString("manual",""));root.addView(e);
  Button loc=new Button(this);loc.setText("授权定位并刷新");loc.setOnClickListener(v->{requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION,android.Manifest.permission.ACCESS_COARSE_LOCATION},1);save(e);});root.addView(loc);
  Button save=new Button(this);save.setText("保存城市并刷新");save.setOnClickListener(v->save(e));root.addView(save);
  setContentView(root);
 }
 void save(EditText e){getSharedPreferences("w",0).edit().putString("manual",e.getText().toString().trim()).apply();WeatherWidget.refreshAll(this);Toast.makeText(this,"已刷新",Toast.LENGTH_SHORT).show();}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);WeatherWidget.refreshAll(this);}
}
