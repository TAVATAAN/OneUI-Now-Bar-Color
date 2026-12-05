#!/usr/bin/env python3
"""Host doubles exercise production helpers; no Android/LSPosed runtime implied."""
import argparse
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
DOUBLES = {
'android/os/Build.java': 'package android.os; public class Build { public static class VERSION { public static int SDK_INT=35; } }',
'com/samsung/android/app/facewidget/presentation/NowBarMediaCardView.java': '''package com.samsung.android.app.facewidget.presentation;
import android.view.View;
public class NowBarMediaCardView extends View {
 public boolean l0; public int j0; public float w0=100;
 public boolean C, D; public boolean M=true; public float E=0f;
 public View p1=new View(),o1=new View(),t1=new View(),v1=new View(),w1=new View(),P=new View();
 public NowBarMediaCardView(){
  registerChild("stack_background_cardview",p1);
  registerChild("nowbar_cardview_background",o1);
  registerChild("nowbar_cardview_bgview_for_media_setting",t1);
  registerChild("background_shader_view",v1);
  registerChild("background_shader_parent",w1);
  registerChild("nowbar_card_border_stroke_view",P);
 }
 public boolean isExpanded(){return l0;} public int getCardState(){return j0;}
 public View getBorderStrokeView(){return P;}
}''',
'com/samsung/android/app/facewidget/presentation/NowBarOngoingCardView.java': '''package com.samsung.android.app.facewidget.presentation;
import android.view.View;
public class NowBarOngoingCardView extends android.view.ViewGroup {
 public static class NowbarCardSettingView extends View {}
 public boolean D=true, u=false; public float w=0f; public int U=0; public int w0=-1;
 public Object s1=new Object();
 public View B=new View(), F=new View(), x=null, y=null, l0=new View();
 public android.view.ViewGroup G=new android.view.ViewGroup();
  public View K=new NowbarCardSettingView();
  public View nudge=new View(), normalText=new View(), chronRoot=new View();
  public com.google.android.material.card.MaterialCardView actionBg=new com.google.android.material.card.MaterialCardView();
  public int bCalls=0, eCalls=0;
  public NowBarOngoingCardView(){
   registerChild("nowbar_cardview_background",B);
   registerChild("normal_content_rootview",G);
   registerChild("nowbar_card_border_stroke_view",F);
   registerChild("gradient_view",l0);
   registerChild("nudge_container",nudge);
   registerChild("normal_text_container",normalText);
   registerChild("ongoing_card_chronometer_root_view",chronRoot);
   registerChild("ongoing_sec_action_bg",actionBg);
   addView(B);
   addView(actionBg);
  }
  public View getCardViewContainer(){return B;}
  public View getCardBGViewForGuidingEffect(){return x;}
  public View getCardOuterGlowView(){return y;}
  public View getGradientBgView(){return l0;}
  public View getBorderStrokeView(){return F;}
  public float getNormalCardRadius(){return 48f;}
  public boolean getLockscreenViewMode(){return D;}
  public boolean getDozing(){return u;}
  public float getDarkAmount(){return w;}
  public int getCardState(){return U;}
  public boolean isExpanded(){return false;}
  public void B(){bCalls++;}
  public void E(){eCalls++;}
}''',
'com/google/android/material/card/MaterialCardView.java': '''package com.google.android.material.card;
public class MaterialCardView extends android.view.View {}''',
'com/samsung/android/app/facewidget/presentation/NowBarExternalViewCardView.java': '''package com.samsung.android.app.facewidget.presentation;
import android.view.View;
import io.github.tavataan.nowbarcolor.HostTests;
public class NowBarExternalViewCardView extends View {
  public boolean z=true, r=false, Q=false; public float t=0f; public int O=0;
  public Object l0=new Object();
  public HostTests.NativeCard x=new HostTests.NativeCard();
  public View u=new View(), v=new View(), F=new View(), f0=new View();
  public int aCalls=0;
  public NowBarExternalViewCardView(){
   registerChild("nowbar_cardview_background",x);
   registerChild("nowbar_cardview_bgview_for_guidingeffect",u);
   registerChild("nowbar_cardview_guidingeffect_view",v);
   registerChild("nowbar_card_border_stroke_view",F);
   registerChild("gradient_view",f0);
  }
  public View getCardViewContainer(){return x;}
  public View getCardBGViewForGuidingEffect(){return u;}
  public View getCardGuidingEffectView(){return v;}
  public View getBorderStrokeView(){return F;}
  public View getGradientBgView(){return f0;}
  public float getNormalCardRadius(){return 46f;}
  public float getDarkAmount(){return t;}
  public int getCardState(){return O;}
  public void A(){aCalls++;}
}''',
'com/samsung/android/app/facewidget/presentation/NowBarBriefCardView.java': '''package com.samsung.android.app.facewidget.presentation;
import android.view.View;
public class NowBarBriefCardView extends View {
  public boolean D=true, u=false; public float w=0.25f; public int U=0;
  public View B=new View(), briefBg=new View();
  public android.view.ViewGroup G=new android.view.ViewGroup();
  public int bCalls=0, fCalls=0, l0Calls=0, eCalls=0; public float lastDark=-1f;
  public NowBarBriefCardView(){
   registerChild("nowbar_cardview_background",B);
   registerChild("normal_content_rootview",G);
   registerChild("nowbar_cardview_background_for_now_brief",briefBg);
  }
  public View getCardViewContainer(){return B;}
  public float getNormalCardRadius(){return 44f;}
  public float getNormalCardWidth(){return 636f;}
  public float getNormalCardHeight(){return 168f;}
  public boolean getLockscreenViewMode(){return D;}
  public boolean getDozing(){return u;}
  public float getDarkAmount(){return w;}
  public int getCardState(){return U;}
  public boolean isExpanded(){return false;}
  public void B(){bCalls++;}
  public void f(float dark){fCalls++; lastDark=dark;}
  public void l0(){l0Calls++;}
  public void E(){eCalls++;}
}''',
'com/samsung/android/app/facewidget/presentation/NowBarBatteryCardView.java': '''package com.samsung.android.app.facewidget.presentation;
import android.view.View;
import android.view.ViewGroup;
public class NowBarBatteryCardView extends ViewGroup {
  public boolean D=true, u=false, expanded=false; public float w=0.0f; public int U=0, heightPx=600;
  public View B=new View(), F=new View(), m1=new View(), q1=new View();
  public android.view.ViewGroup G=new android.view.ViewGroup();
  public int bCalls=0;
  public NowBarBatteryCardView(){
   registerChild("nowbar_cardview_background",B);
   registerChild("normal_content_rootview",G);
   registerChild("nowbar_card_border_stroke_view",F);
   registerChild("battery_progressbar_container",m1);
   registerChild("battery_progressbar",q1);
   addView(B);
  }
  @Override public int getHeight(){return heightPx;}
  public View getCardViewContainer(){return B;}
  public View getBorderStrokeView(){return F;}
  public float getNormalCardRadius(){return 48f;}
  public boolean getLockscreenViewMode(){return D;}
  public boolean getDozing(){return u;}
  public float getDarkAmount(){return w;}
  public int getCardState(){return U;}
  public boolean isExpanded(){return expanded;}
  public void B(){bCalls++;}
}''',
'android/os/Looper.java': """package android.os; import java.util.ArrayList;
public class Looper { public final ArrayList<Runnable> queue=new ArrayList<>();
public static final Looper MAIN=new Looper(); public static Looper getMainLooper(){return MAIN;}
public static Looper myLooper(){return MAIN;} }""",
'android/os/Handler.java': """package android.os;
public class Handler { private Looper looper; public Handler(Looper l){looper=l;}
public Looper getLooper(){return looper;} public boolean post(Runnable r){looper.queue.add(r);return true;}
public boolean postDelayed(Runnable r,long t){return post(r);} public void removeCallbacks(Runnable r){looper.queue.removeIf(x->x==r);}
public void removeCallbacksAndMessages(Object token){if(token==null)looper.queue.clear();}
public void one(){looper.queue.remove(0).run();} public int pending(){return looper.queue.size();} }""",
'android/os/HandlerThread.java': """package android.os;
public class HandlerThread { private final Looper looper=new Looper();
public HandlerThread(String n,int p){} public void start(){} public Looper getLooper(){return looper;}
public boolean quitSafely(){return true;} }""",
'android/os/UserManager.java': """package android.os;
public class UserManager { public static boolean unlocked=true; public boolean isUserUnlocked(){return unlocked;} }""",
'android/os/Bundle.java': """package android.os; import java.util.HashMap; public class Bundle {
private final HashMap<String,Object> map=new HashMap<>();
public void putString(String k,String v){map.put(k,v);}
public String getString(String k){return getString(k,null);}
public String getString(String k,String fallback){Object v=map.get(k);return v instanceof String?(String)v:fallback;} }""",
'android/content/IntentFilter.java': """package android.content; public class IntentFilter {
public final java.util.ArrayList<String> actions=new java.util.ArrayList<>();
public void addAction(String a){actions.add(a);} }""",
'android/content/Intent.java': """package android.content; import java.util.HashMap; public class Intent {
private String action; private final HashMap<String,String> extras=new HashMap<>();
public Intent(){} public Intent(String a){action=a;} public String getAction(){return action;}
public Intent putExtra(String k,String v){extras.put(k,v);return this;}
public String getStringExtra(String k){return extras.get(k);} public Intent addFlags(int f){return this;} }""",
'android/content/BroadcastReceiver.java': """package android.content;
public abstract class BroadcastReceiver { public abstract void onReceive(Context c, Intent i); }""",
'android/database/ContentObserver.java': """package android.database;
public class ContentObserver { public ContentObserver(android.os.Handler h){}
public void onChange(boolean selfChange){} public void onChange(boolean selfChange,android.net.Uri uri){} }""",
'android/app/WallpaperColors.java': """package android.app;
public class WallpaperColors {
public android.graphics.Color getPrimaryColor(){return null;}
public android.graphics.Color getSecondaryColor(){return null;}
public android.graphics.Color getTertiaryColor(){return null;} }""",
'android/app/WallpaperManager.java': """package android.app; import java.util.*;
public class WallpaperManager { public static final int FLAG_LOCK=2;
public interface OnColorsChangedListener { void onColorsChanged(WallpaperColors colors, int which); }
private static final WallpaperManager INST=new WallpaperManager();
public final HashSet<OnColorsChangedListener> listeners=new HashSet<>();
public static WallpaperManager getInstance(android.content.Context c){return INST;}
public WallpaperColors getWallpaperColors(int which){return null;}
public void addOnColorsChangedListener(OnColorsChangedListener l,android.os.Handler h){if(l!=null)listeners.add(l);}
public void removeOnColorsChangedListener(OnColorsChangedListener l){listeners.remove(l);} }""",
'android/content/Context.java': """package android.content; import java.util.*; public class Context {
public static final int MODE_PRIVATE=0, RECEIVER_EXPORTED=2;
private java.io.File filesDir;
public final HashSet<BroadcastReceiver> receivers=new HashSet<>();
public final HashMap<String,SharedPreferences> prefs=new HashMap<>();
public int sharedPrefReads=0;
private final ContentResolver resolver=new ContentResolver();
private final android.os.UserManager um=new android.os.UserManager();
public void setFilesDir(java.io.File d){filesDir=d;} public java.io.File getFilesDir(){return filesDir;}
public boolean isDeviceProtectedStorage(){return true;}
public android.content.pm.PackageManager getPackageManager(){return null;}
public Context getApplicationContext(){return this;} public String getPackageName(){return "com.android.systemui";}
public android.content.res.Resources getResources(){return new android.content.res.Resources();}
public ContentResolver getContentResolver(){return resolver;}
@SuppressWarnings("unchecked")
public <T> T getSystemService(Class<T> cls){return cls==android.os.UserManager.class?(T)um:null;}
public SharedPreferences getSharedPreferences(String n,int m){sharedPrefReads++;return prefs.get(n);}
public Intent registerReceiver(BroadcastReceiver r,IntentFilter f){if(r!=null)receivers.add(r);return null;}
public Intent registerReceiver(BroadcastReceiver r,IntentFilter f,int flags){if(r!=null)receivers.add(r);return null;}
public void unregisterReceiver(BroadcastReceiver r){receivers.remove(r);}
public void sendBroadcast(Intent i){} }""",
'android/app/Application.java': """package android.app;
public class Application extends android.content.Context { public void onCreate(){} }""",
'android/content/ContentProvider.java': """package android.content;
public abstract class ContentProvider {
private Context ctx;
public void attachInfo(Context c,android.content.pm.ProviderInfo info){ctx=c;}
public final Context getContext(){return ctx;} }""",
'androidx/cardview/widget/CardView.java': """package androidx.cardview.widget;
public class CardView extends android.view.View {
public int lastCardBg;
public void setCardBackgroundColor(int color){lastCardBg=color;}
public void setCardBackgroundColor(android.content.res.ColorStateList color){if(color!=null)lastCardBg=color.getDefaultColor();} }""",
'com/samsung/android/genui/model/style/BaseStyle.java': """package com.samsung.android.genui.model.style;
import java.util.*;
public class BaseStyle {
public String backgroundStyle="solid";
public List<Integer> getBackgroundColor(){return Arrays.asList(0xff000000,0xff000000);}
public List<Integer> getBackgroundDarkColor(){return Arrays.asList(0xff000000,0xff000000);}
public String getBackgroundStyle(){return backgroundStyle;}
public Float getBackgroundAlpha(){return 1.0f;}
public String getStrokeStyle(){return "stroke";}
public List<Integer> getStrokeColor(){return Arrays.asList(0xffffffff,0xffffffff);}
public List<Integer> getStrokeDarkColor(){return Arrays.asList(0xffffffff,0xffffffff);} }""",
'com/samsung/android/genui/kit/nodes/StyleBox.java': """package com.samsung.android.genui.kit.nodes;
import android.content.Context;
import android.view.View;
import com.samsung.android.genui.model.style.BaseStyle;
public class StyleBox {
public void updateBlur(View view,Context ctx,BaseStyle style){} }""",
'android/util/LruCache.java': '''package android.util;
import java.util.*;
public class LruCache<K,V> {
 private final LinkedHashMap<K,V> map;
 public LruCache(int maxSize) { map=new LinkedHashMap<>(16,0.75f,true); }
 protected int sizeOf(K k, V v) { return 1; }
 public synchronized V get(K k) { return map.get(k); }
 public synchronized V put(K k, V v) { return map.put(k, v); }
 public synchronized V remove(K k) { return map.remove(k); }
 public synchronized Map<K,V> snapshot() { return new LinkedHashMap<>(map); }
}''',
'android/net/Uri.java': '''package android.net;
import java.util.*;
public class Uri {
 private final String raw;
 protected Uri(String s){this.raw=s;}
 public static Uri parse(String s){return new Uri(s==null?"":s);}
 public String toString(){return raw;}
 public List<String> getPathSegments(){
  int scheme=raw.indexOf("://");
  String rest=scheme>=0?raw.substring(scheme+3):raw;
  int slash=rest.indexOf('/');
  if(slash<0)return Collections.emptyList();
  String path=rest.substring(slash+1);
  if(path.isEmpty())return Collections.emptyList();
  return Arrays.asList(path.split("/"));
 }
}''',
'android/content/ContentResolver.java': """package android.content; import java.util.*; public class ContentResolver {
public final HashSet<android.database.ContentObserver> observers=new HashSet<>();
public android.os.Bundle call(android.net.Uri u,String m,String a,android.os.Bundle b){return new android.os.Bundle();}
public android.os.ParcelFileDescriptor openFileDescriptor(android.net.Uri u,String m) throws java.io.FileNotFoundException {return null;}
public void registerContentObserver(android.net.Uri u,boolean d,android.database.ContentObserver o){if(o!=null)observers.add(o);}
public void unregisterContentObserver(android.database.ContentObserver o){observers.remove(o);}
public void notifyChange(android.net.Uri u,android.database.ContentObserver o){} }""",
'android/content/res/Configuration.java': '''package android.content.res;
public class Configuration { public static final int UI_MODE_NIGHT_MASK=48, UI_MODE_NIGHT_YES=32; public int uiMode=16;
 public Configuration(){} public Configuration(Configuration other){uiMode=other.uiMode;}
 public boolean equals(Configuration other){return other!=null && uiMode==other.uiMode;} }''',
'android/content/res/AssetManager.java': 'package android.content.res; public class AssetManager {}',
'android/content/res/Resources.java': '''package android.content.res;
import android.util.DisplayMetrics;
import java.util.HashMap;
public class Resources { public final Configuration config=new Configuration(); public final DisplayMetrics metrics=new DisplayMetrics(); {metrics.density=3.0f;}
 private final AssetManager assets=new AssetManager(); public AssetManager getAssets(){return assets;}
 public Configuration getConfiguration(){return config;} public DisplayMetrics getDisplayMetrics(){return metrics;}
 private static final HashMap<String,Integer> names=new HashMap<>(); private static final HashMap<Integer,String> rev=new HashMap<>(); private static int nextId=0x7d0a0100;
 public synchronized int registerId(String n){Integer cur=names.get(n); if(cur!=null)return cur; int id=nextId++; names.put(n,id); rev.put(id,n); return id;}
 public synchronized int getIdentifier(String n,String d,String p){Integer cur=names.get(n); return cur!=null?cur:0;}
 public synchronized String getResourceEntryName(int id){String s=rev.get(id); return s!=null?s:""; } }''',
'android/provider/Settings.java': """package android.provider; public class Settings {
public static class System { public static int reduce; public static final java.util.HashMap<String,String> map=new java.util.HashMap<>();
 public static android.net.Uri getUriFor(String k){return android.net.Uri.parse("content://settings/system/"+k);}
 public static String getString(android.content.ContentResolver r,String k){return map.containsKey(k)?map.get(k):"{\\\"masterEnabled\\\":false}";}
 public static boolean putString(android.content.ContentResolver r,String k,String v){map.put(k,v);return true;}
 public static int getInt(android.content.ContentResolver r,String k,int d){return "accessibility_reduce_transparency".equals(k)?reduce:d;}
 public static boolean putInt(android.content.ContentResolver r,String k,int v){return true;} }
public static class Global {
 public static android.net.Uri getUriFor(String k){return android.net.Uri.parse("content://settings/global/"+k);}
 public static String getString(android.content.ContentResolver r,String k){return null;} } }""",
'android/util/Log.java': """package android.util; public class Log {
public static final int VERBOSE=2, DEBUG=3, INFO=4, WARN=5, ERROR=6, ASSERT=7;
public static int i(String t,String m){return 0;}
public static int w(String t,String m){return 0;}
public static int d(String t,String m){return 0;}
public static int e(String t,String m){return 0;}
public static int println(int p,String t,String m){return 0;}
public static int e(String t,String m,Throwable e){throw new AssertionError(m,e);} }""",
'org/json/JSONObject.java': '''package org.json;
import java.util.LinkedHashMap;
import java.util.Map;
public class JSONObject {
 private String raw;
 private final LinkedHashMap<String,Object> map = new LinkedHashMap<>();
 public JSONObject(){}
 public JSONObject(String json) throws JSONException {
  this.raw=json;
  if(json!=null){
   String body=json.trim();
   if(body.startsWith("{") && body.endsWith("}")) body=body.substring(1,body.length()-1);
   int i=0, n=body.length();
   while(i<n){
    while(i<n && (body.charAt(i)==' '||body.charAt(i)==',')) i++;
    if(i>=n || body.charAt(i)!='"') break;
    int kEnd=body.indexOf('"', i+1); if(kEnd<0) break;
    String k=body.substring(i+1,kEnd);
    int colon=body.indexOf(':', kEnd+1); if(colon<0) break;
    i=colon+1; while(i<n && body.charAt(i)==' ') i++;
    if(i<n && body.charAt(i)=='"'){
     int vEnd=body.indexOf('"', i+1); if(vEnd<0) break;
     map.put(k, body.substring(i+1,vEnd)); i=vEnd+1;
    } else {
     int vEnd=i; while(vEnd<n && body.charAt(vEnd)!=',') vEnd++;
     String tok=body.substring(i,vEnd).trim();
     if("true".equals(tok)||"false".equals(tok)) map.put(k, Boolean.valueOf(tok));
     else { try{ map.put(k, Long.valueOf(tok)); }catch(Exception e){ try{ map.put(k, Double.valueOf(tok)); }catch(Exception e2){ map.put(k, tok); } } }
     i=vEnd+1;
    }
   }
  }
 }
 public boolean optBoolean(String name,boolean fallback){
  Object v=map.get(name); if(v instanceof Boolean) return (Boolean)v;
  if(raw!=null && raw.contains("\\""+name+"\\":false"))return false;
  if(raw!=null && raw.contains("\\""+name+"\\":true"))return true;
  return fallback;
 }
 public int optInt(String name,int fallback){
  Object v=map.get(name); return v instanceof Number ? ((Number)v).intValue() : fallback;
 }
 public long optLong(String name,long fallback){
  Object v=map.get(name); return v instanceof Number ? ((Number)v).longValue() : fallback;
 }
 public double optDouble(String name,double fallback){
  Object v=map.get(name); return v instanceof Number ? ((Number)v).doubleValue() : fallback;
 }
 public String optString(String name,String fallback){
  Object v=map.get(name); return v instanceof String ? (String)v : fallback;
 }
 public JSONObject optJSONObject(String name){return null;}
 public JSONObject put(String name,boolean value) throws JSONException {map.put(name,value);return this;}
 public JSONObject put(String name,int value) throws JSONException {map.put(name,value);return this;}
 public JSONObject put(String name,long value) throws JSONException {map.put(name,value);return this;}
 public JSONObject put(String name,double value) throws JSONException {map.put(name,value);return this;}
 public JSONObject put(String name,Object value) throws JSONException {map.put(name,value);return this;}
 @Override public String toString(){
  StringBuilder sb=new StringBuilder("{"); boolean first=true;
  for(Map.Entry<String,Object> e:map.entrySet()){
   if(!first)sb.append(','); first=false;
   sb.append('"').append(e.getKey()).append("\\":");
   Object v=e.getValue();
   if(v instanceof Number||v instanceof Boolean)sb.append(v);
   else sb.append('"').append(String.valueOf(v)).append('"');
  }
  return sb.append('}').toString();
 }
}''',
'android/content/res/ColorStateList.java': '''package android.content.res;
public class ColorStateList { private int color; public ColorStateList(int c){color=c;}
public static ColorStateList valueOf(int c){return new ColorStateList(c);}
public boolean isStateful(){return false;} public int getDefaultColor(){return color;} }''',
'android/util/DisplayMetrics.java': 'package android.util; public class DisplayMetrics { public float density=3.0f; }',
'android/graphics/Rect.java': '''package android.graphics;
public class Rect {
 public int left, top, right, bottom;
 public Rect(){} public Rect(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}
 public int width(){return right-left;} public int height(){return bottom-top;}
 public boolean isEmpty(){return left>=right||top>=bottom;}
}''',
'android/graphics/ColorFilter.java': 'package android.graphics; public class ColorFilter {}',
'android/graphics/ColorMatrix.java': '''package android.graphics;
public class ColorMatrix {
 public ColorMatrix(){}
 public ColorMatrix(float[] src){}
 public void setSaturation(float sat){}
 public void postConcat(ColorMatrix postmatrix){}
}''',
'android/graphics/ColorMatrixColorFilter.java': '''package android.graphics;
public class ColorMatrixColorFilter extends ColorFilter {
 public ColorMatrixColorFilter(ColorMatrix matrix){}
}''',
'android/graphics/Path.java': '''package android.graphics;
public class Path {
 public enum Direction { CW, CCW }
 public void reset(){}
 public void addRoundRect(RectF r,float rx,float ry,Direction d){}
}''',
'android/graphics/RectF.java': '''package android.graphics;
public class RectF {
 public float left, top, right, bottom;
 public RectF(){}
 public RectF(float l,float t,float r,float b){left=l;top=t;right=r;bottom=b;}
 public void set(Rect r){if(r!=null){left=r.left;top=r.top;right=r.right;bottom=r.bottom;}}
 public void set(float l,float t,float r,float b){left=l;top=t;right=r;bottom=b;}
}''',
'android/graphics/Matrix.java': '''package android.graphics;
public class Matrix {
 private float sx=1f, sy=1f, tx=0f, ty=0f;
 public void setScale(float sx,float sy){this.sx=sx;this.sy=sy;this.tx=0f;this.ty=0f;}
 public boolean postTranslate(float dx,float dy){this.tx+=dx;this.ty+=dy;return true;}
 public void getValues(float[] values){
  if(values!=null && values.length>=9){
   values[0]=sx; values[1]=0f; values[2]=tx;
   values[3]=0f; values[4]=sy; values[5]=ty;
   values[6]=0f; values[7]=0f; values[8]=1f;
  }
 }
}''',
'android/graphics/Shader.java': '''package android.graphics;
public class Shader {
 public enum TileMode { CLAMP, REPEAT, MIRROR }
 public void setLocalMatrix(Matrix localM){}
}''',
'android/graphics/LinearGradient.java': '''package android.graphics;
public class LinearGradient extends Shader {
 public LinearGradient(float x0,float y0,float x1,float y1,int[] colors,float[] positions,TileMode tile){}
 public LinearGradient(float x0,float y0,float x1,float y1,int color0,int color1,TileMode tile){}
}''',
'android/graphics/RadialGradient.java': '''package android.graphics;
public class RadialGradient extends Shader {
 public RadialGradient(float cx,float cy,float r,int[] colors,float[] stops,TileMode tile){}
}''',
'android/graphics/BitmapShader.java': '''package android.graphics;
public class BitmapShader extends Shader {
 public BitmapShader(Bitmap bmp,TileMode tx,TileMode ty){}
}''',
'android/graphics/Paint.java': '''package android.graphics;
public class Paint {
 public static final int ANTI_ALIAS_FLAG=1, FILTER_BITMAP_FLAG=2;
 public enum Style { FILL, STROKE, FILL_AND_STROKE }
 private Style style=Style.FILL; private Shader shader; private int color, alpha=255; private float strokeWidth; private ColorFilter cf;
 public Paint(){}
 public Paint(int flags){}
 public void setStyle(Style s){style=s;}
 public void setStrokeWidth(float w){strokeWidth=w;}
 public float getStrokeWidth(){return strokeWidth;}
 public Shader setShader(Shader s){shader=s;return s;}
 public Shader getShader(){return shader;}
 public void setColor(int c){color=c;alpha=(c>>>24)&0xff;}
 public int getColor(){return color;}
 public void setAlpha(int a){alpha=a;}
 public int getAlpha(){return alpha;}
 public ColorFilter setColorFilter(ColorFilter f){cf=f;return f;}
}''',
'android/graphics/Canvas.java': '''package android.graphics;
public class Canvas {
 private int saveCount=0;
 public int save(){return ++saveCount;}
 public void restoreToCount(int count){saveCount=Math.max(0,count-1);}
 public boolean clipPath(Path p){return true;}
 public void concat(Matrix m){}
 public void drawRoundRect(RectF r,float rx,float ry,Paint p){}
 public void drawColor(int c){}
 public void drawBitmap(Bitmap b,Matrix m,Paint p){}
}''',
'android/graphics/ImageDecoder.java': '''package android.graphics;
import android.content.ContentResolver;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import java.io.File;
import java.io.IOException;
public class ImageDecoder {
 public static final int ALLOCATOR_SOFTWARE = 1;
 public static class Source {}
 public static class ImageInfo {
  public android.util.Size getSize(){return new android.util.Size(100,100);}
 }
 public interface OnHeaderDecodedListener {
  void onHeaderDecoded(ImageDecoder decoder, ImageInfo info, Source source);
 }
 public static Source createSource(File f){return new Source();}
 public static Source createSource(ContentResolver cr, Uri u){return new Source();}
 public void setTargetSize(int w, int h){}
 public void setAllocator(int a){}
 public static Drawable decodeDrawable(Source s, OnHeaderDecodedListener l) throws IOException {return null;}
 public static Bitmap decodeBitmap(Source s, OnHeaderDecodedListener l) throws IOException {return null;}
}''',
'android/util/Size.java': '''package android.util;
public class Size {
 private final int w, h;
 public Size(int w,int h){this.w=w;this.h=h;}
 public int getWidth(){return w;}
 public int getHeight(){return h;}
}''',
'android/graphics/drawable/Drawable.java': '''package android.graphics.drawable;
import android.content.res.ColorStateList; import android.graphics.*;
public class Drawable {
 public interface Callback {
  void invalidateDrawable(Drawable who);
  void scheduleDrawable(Drawable who, Runnable what, long when);
  void unscheduleDrawable(Drawable who, Runnable what);
 }
 private int alpha=255; private boolean visible=true; private ColorFilter filter; private ColorStateList tint;
 private Callback callback;
 private final Rect bounds=new Rect();
 public Rect getBounds(){return bounds;}
 public void setBounds(int l,int t,int r,int b){bounds.left=l;bounds.top=t;bounds.right=r;bounds.bottom=b;}
 public void draw(Canvas c){} public void invalidateSelf(){}
 public void setCallback(Callback cb){callback=cb;} public Callback getCallback(){return callback;}
 public int getIntrinsicWidth(){return -1;} public int getIntrinsicHeight(){return -1;}
 public int getAlpha(){return alpha;} public void setAlpha(int a){alpha=a;}
 public boolean isVisible(){return visible;} public boolean setVisible(boolean v,boolean r){boolean changed=v!=visible;visible=v;return changed;}
 public void setTintList(ColorStateList t){tint=t;} public ColorStateList inspectTint(){return tint;}
 public void setTint(int c){setTintList(new ColorStateList(c));}
 public void setTintMode(PorterDuff.Mode m){} public void setTintBlendMode(BlendMode m){}
 public void setColorFilter(ColorFilter f){filter=f;} public ColorFilter getColorFilter(){return filter;}
 public void clearColorFilter(){setColorFilter(null);}
 protected void onBoundsChange(Rect bounds){}
}''',
'android/graphics/drawable/AnimatedImageDrawable.java': '''package android.graphics.drawable;
import android.graphics.Canvas;
public class AnimatedImageDrawable extends Drawable {
 public static final int REPEAT_INFINITE = -1;
 private boolean running = false;
 private int repeatCount = 0;
 private int iw = 320, ih = 180;
 public int drawCalls = 0;
 public AnimatedImageDrawable(){}
 public AnimatedImageDrawable(int w, int h){this.iw=w;this.ih=h;}
 public void setRepeatCount(int c){repeatCount=c;}
 public int getRepeatCount(){return repeatCount;}
 public void start(){running=true;}
 public void stop(){running=false;}
 public boolean isRunning(){return running;}
 @Override public int getIntrinsicWidth(){return iw;}
 @Override public int getIntrinsicHeight(){return ih;}
 @Override public void draw(Canvas c){drawCalls++;}
}''',
'android/graphics/drawable/GradientDrawable.java': '''package android.graphics.drawable;
import android.content.res.ColorStateList;
public class GradientDrawable extends Drawable {
 public enum Orientation { TOP_BOTTOM, LEFT_RIGHT }
 private int[] colors; private float radius; private ColorStateList color;
 private Orientation orientation=Orientation.TOP_BOTTOM;
 public static final int RECTANGLE=0,LINEAR_GRADIENT=0;
 public int[] getColors(){return colors==null?null:colors.clone();}
 public void setColors(int[] c){setColors(c,null);} public void setColors(int[] c,float[] offsets){colors=c;color=null;}
 public void setShape(int s){} public void setGradientType(int t){}
 public Orientation getOrientation(){return orientation;} public void setOrientation(Orientation o){orientation=o;}
 public float getCornerRadius(){return radius;} public void setCornerRadius(float r){radius=r;}
 public ColorStateList getColor(){return color;} public void setColor(int c){setColor(new ColorStateList(c));} public void setColor(ColorStateList c){color=c;colors=null;}
}''',
'android/view/ViewParent.java': 'package android.view; public interface ViewParent { ViewParent getParent(); }',
'android/view/ViewTreeObserver.java': '''package android.view;
import java.util.ArrayList;
public class ViewTreeObserver {
 public interface OnPreDrawListener { boolean onPreDraw(); }
 public boolean alive=true; public int adds=0;
 public final ArrayList<OnPreDrawListener> listeners=new ArrayList<>();
 public boolean isAlive(){return alive;}
 public void addOnPreDrawListener(OnPreDrawListener l){adds++;listeners.add(l);}
 public void removeOnPreDrawListener(OnPreDrawListener l){listeners.remove(l);}
 public void draw(){for(OnPreDrawListener l:new ArrayList<>(listeners))if(!l.onPreDraw())throw new AssertionError("draw blocked");}
}''',
'android/view/View.java': '''package android.view;
import android.content.Context; import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import java.util.ArrayList;
public class View implements ViewParent {
 public interface OnAttachStateChangeListener { void onViewAttachedToWindow(View v); void onViewDetachedFromWindow(View v); }
 private final ArrayList<OnAttachStateChangeListener> attach=new ArrayList<>();
 private ViewTreeObserver tree=new ViewTreeObserver();
 public Resources resources=new Resources(); private final Context context=new Context();
 private final java.util.HashMap<Integer,View> idViews=new java.util.HashMap<>();
 public ViewParent parent;
 public static final int VISIBLE=0,INVISIBLE=4,GONE=8,NO_ID=-1;
 private int viewId=NO_ID;
 private int visibility=VISIBLE; private float alpha=1f, elevation=6f;
 public void registerChild(String entry, View child){
  int id=resources.registerId(entry);
  if(child!=null){child.viewId=id; child.resources=resources; idViews.put(id,child);}
 }
 public int getId(){return viewId;} public View findViewById(int id){return idViews.get(id);}
 public int getVisibility(){return visibility;} public void setVisibility(int v){visibility=v;}
 public int getWindowVisibility(){return VISIBLE;}
 public int getWidth(){return 100;} public int getHeight(){return 48;}
 public float getAlpha(){return alpha;} public void setAlpha(float a){alpha=a;}
 public float getElevation(){return elevation;} public void setElevation(float e){elevation=e;}
 private Drawable fg;
 public Drawable getForeground(){return fg;} public void setForeground(Drawable d){fg=d;}
 public Resources getResources(){return resources;}
 public Context getContext(){return context;}
 public ViewParent getParent(){return parent;}
 public boolean failGetter; public boolean attached=true; public int invalidations, backgrounds, blurSets; private Drawable bg; private final Drawable blurBg=new Drawable(); private boolean clip;
 private SemBlurInfo blur;
 public void addOnAttachStateChangeListener(OnAttachStateChangeListener l){attach.add(l);}
 public void removeOnAttachStateChangeListener(OnAttachStateChangeListener l){attach.remove(l);}
 public java.util.List<OnAttachStateChangeListener> inspectAttachListeners(){return attach;}
 public ViewTreeObserver getViewTreeObserver(){return tree;}
 public boolean isAttachedToWindow(){return attached;}
 public void invalidate(){invalidations++;}
 private android.content.res.ColorStateList backgroundTint;
 public android.content.res.ColorStateList getBackgroundTintList(){return backgroundTint;}
 public void setBackgroundTintList(android.content.res.ColorStateList t){backgroundTint=t;if(bg!=null)bg.setTintList(t);}
 public Drawable getBackground(){return bg;} public void setBackground(Drawable d){backgrounds++;bg=d;if(bg!=null)bg.setTintList(backgroundTint);}
 public boolean getClipToOutline(){return clip;} public void setClipToOutline(boolean b){clip=b;}
 public void semSetBlurInfo(SemBlurInfo b){blurSets++;blur=b;if(b!=null)bg=blurBg;else if(bg==blurBg)bg=null;}
 public SemBlurInfo semGetBlurInfo(){if(failGetter)throw new IllegalStateException();return blur;}
 public SemBlurInfo inspectBlur(){return blur;}
 public void detach(){attached=false;for(OnAttachStateChangeListener l:new ArrayList<>(attach))l.onViewDetachedFromWindow(this);tree.alive=false;}
 public void attach(){tree=new ViewTreeObserver();attached=true;for(OnAttachStateChangeListener l:new ArrayList<>(attach))l.onViewAttachedToWindow(this);}
}''',
'android/view/SemBlurInfo.java': '''package android.view;
public class SemBlurInfo {
 public static int builds;
 public int mode, radius, bgColor; public float corner, sat, curve, minX, maxX, minY, maxY;
 public static class Builder {
  private final SemBlurInfo info=new SemBlurInfo(); private boolean badPreset;
  public Builder(int mode){info.mode=mode;}
  public Builder setColorCurvePreset(int v){if(v==54)badPreset=true;return this;}
  public Builder setRadius(int r){info.radius=r;return this;}
  public Builder setColorCurve(float s,float c,float x0,float x1,float y0,float y1){
   info.sat=s;info.curve=c;info.minX=x0;info.maxX=x1;info.minY=y0;info.maxY=y1;return this;
  }
  public Builder setBackgroundCornerRadius(float v){info.corner=v;return this;}
  public Builder setBackgroundColor(int c){info.bgColor=c;return this;}
  public SemBlurInfo build(){if(badPreset)throw new IllegalStateException("Invalid preset");builds++;return info;}
 }
}''',
'android/view/ViewGroup.java': '''package android.view;
import java.util.ArrayList;
public class ViewGroup extends View {
 private final ArrayList<View> children=new ArrayList<>();
 public void addView(View v){children.add(v);}
 public int getChildCount(){return children.size();} public View getChildAt(int i){return children.get(i);} }''',
'android/widget/TextView.java': '''package android.widget;
import android.content.res.ColorStateList;
public class TextView extends android.view.View {
 private ColorStateList textColors=ColorStateList.valueOf(0xFFFFFFFF);
 public float lastShadowRadius; public int lastShadowColor;
 public CharSequence getText(){return "";}
 public ColorStateList getTextColors(){return textColors;}
 public void setTextColor(int c){textColors=ColorStateList.valueOf(c);}
 public void setTextColor(ColorStateList c){if(c!=null)textColors=c;}
 public void setShadowLayer(float r,float dx,float dy,int c){lastShadowRadius=r;lastShadowColor=c;} }''',
'android/widget/ImageView.java': '''package android.widget;
import android.content.res.ColorStateList;
public class ImageView extends android.view.View {
 private ColorStateList imageTint;
 public ColorStateList getImageTintList(){return imageTint;}
 public void setImageTintList(ColorStateList t){imageTint=t;} }''',
'io/github/tavataan/nowbarcolor/HostTests.java': '''package io.github.tavataan.nowbarcolor;
import android.view.*; import android.graphics.drawable.*;
import android.content.res.ColorStateList;
import android.content.SharedPreferences;
import java.lang.reflect.*;
import java.util.*;
import io.github.libxposed.api.*;
public class HostTests {
 static int checks;
 static Field hookField(String name)throws Exception {Field f=NowBarHook.class.getDeclaredField(name);f.setAccessible(true);return f;}
 static void checkGradient(View v,int first,int second,String label) {
  check(v.getBackground() instanceof GradientDrawable,label+": drawable exists");
  GradientDrawable g=(GradientDrawable)v.getBackground(); int[] colors=g.getColors();
  check(colors!=null && colors.length==2 && colors[0]==first && colors[1]==second,label+": palette/opacity intact");
  check(g.getAlpha()==255 && g.isVisible() && g.getColorFilter()==null && g.inspectTint()==null && v.getBackgroundTintList()==null,label+": drawable actually visible");
 }
 static void checkForegroundGradient(View v,int first,int second,String label) {
  check(v.getBackground()!=null && !(v.getBackground() instanceof GradientDrawable),label+": native BackgroundBlurDrawable preserved on mBackground");
  check(v.getForeground() instanceof GradientDrawable,label+": foreground gradient drawable exists");
  GradientDrawable g=(GradientDrawable)v.getForeground(); int[] colors=g.getColors();
  check(colors!=null && colors.length==2 && colors[0]==first && colors[1]==second,label+": palette/opacity intact");
  check(g.getAlpha()==255 && g.isVisible() && g.getColorFilter()==null && g.inspectTint()==null && v.getBackgroundTintList()==null,label+": foreground drawable actually visible");
 }
 static void check(boolean b,String label){if(!b)throw new AssertionError(label);checks++;}
 public static class Parent { private int value=7; public int number(){return 8;} public int number(int x){return x;} }
 public static class Child extends Parent {}
 public static class NativeCard extends View {
  int color; int sets; boolean throwGetter; public void setCardBackgroundColor(int c){color=c;sets++;}
  public ColorStateList getCardBackgroundColor(){if(throwGetter)throw new IllegalStateException();return new ColorStateList(color);}
 }
 public static class RoundRectDrawable extends Drawable {
  int paintColor;
  public void setAlpha(int a){super.setAlpha(a); paintColor=(paintColor & 0x00ffffff)|((a & 0xff)<<24);}
 }
 public static class RoundRectCard extends NativeCard {
  final RoundRectDrawable nativeRoundRect=new RoundRectDrawable();
  public RoundRectCard(){setBackground(nativeRoundRect);}
  public void setCardBackgroundColor(int c){super.setCardBackgroundColor(c); nativeRoundRect.paintColor=c;}
 }
 public static void main(String[] args)throws Throwable{
  boolean getter=Boolean.parseBoolean(args[0]);
  android.content.res.Resources ids = new android.content.res.Resources();
  String optional = "only_in_other_asset_table";
  check(CardResourceIds.resolve(ids, "test", optional)==0, "optional resource initially absent");
  int registered = ids.registerId(optional);
  check(CardResourceIds.resolve(ids, "test", optional)==0, "miss reused within asset table");
  check(CardResourceIds.resolve(new android.content.res.Resources(), "test", optional)==registered,
      "independent asset table resolves its own identifier");
  ids.config.uiMode++;
  check(CardResourceIds.resolve(ids, "test", optional)==registered, "configuration change expires miss");
  Child child=new Child();
  Field field=ReflectionCache.field(Child.class,"value");
  check(field.getInt(child)==7,"inherited private field");
  check(field==ReflectionCache.field(Child.class,"value"),"field metadata cached");
  for(int i=0;i<100;i++)check(ReflectionCache.field(Child.class,"absent")==null,"missing field");
  check(ReflectionCache.method(Child.class,"number").invoke(child).equals(8),"getter invoked");
  check(ReflectionCache.method(Child.class,"number",int.class).invoke(child,9).equals(9),"overloads distinct");
  check(ReflectionCache.method(Child.class,"absent")==null,"missing method");

  View reused=new View(); CapsuleStyle.gradient(reused,0x80112233,0x80445566,40);
  Drawable reusedIdentity=reused.getBackground(); reusedIdentity.setAlpha(0);
  CapsuleStyle.gradient(reused,0x80112233,0x80445566,40);
  checkGradient(reused,0x80112233,0x80445566,"reused zero-alpha gradient repaired");
  check(reused.getBackground()==reusedIdentity,"alpha repair keeps drawable identity");
  reusedIdentity.setTint(0); CapsuleStyle.gradient(reused,0x80112233,0x80445566,40);
  checkGradient(reused,0x80112233,0x80445566,"transparent drawable tint repaired");
  reusedIdentity.setColorFilter(new android.graphics.ColorFilter());
  reusedIdentity.setVisible(false,false); CapsuleStyle.gradient(reused,0x80112233,0x80445566,40);
  checkGradient(reused,0x80112233,0x80445566,"filter and drawable visibility repaired");
  ((GradientDrawable)reusedIdentity).setColor(0); CapsuleStyle.gradient(reused,0x80112233,0x80445566,40);
  checkGradient(reused,0x80112233,0x80445566,"native single-color rewrite repaired");
  View tinted=new View(); Drawable tintedOriginal=new Drawable(); tinted.setBackground(tintedOriginal);
  ColorStateList originalTint=new ColorStateList(0x55334455);tinted.setBackgroundTintList(originalTint);
  CapsuleStyle.gradient(tinted,0x80112233,0x80445566,40);
  checkGradient(tinted,0x80112233,0x80445566,"view tint suspended while gradient active");
  CapsuleStyle.restoreGradient(tinted);
  check(tinted.getBackground()==tintedOriginal && tinted.getBackgroundTintList()==originalTint,"native drawable and tint restored");
  CapsuleStyle.gradient(reused,0x00112233,0x00445566,40);
  checkGradient(reused,0x00112233,0x00445566,"intentional zero opacity preserved");
  View view=new View(); Drawable original=new Drawable(); view.setBackground(original);
  CapsuleStyle.gradient(view,11,22,30); Drawable gradient=view.getBackground(); int writes=view.backgrounds;
  for(int i=0;i<100;i++)CapsuleStyle.gradient(view,11,22,30);
  check(view.getBackground()==gradient && view.backgrounds==writes,"stable gradient reused without setBackground");
  CapsuleStyle.gradient(view,33,44,40);
  check(view.getBackground()==gradient && ((GradientDrawable)gradient).getCornerRadius()==40,"gradient/radius update in place");
  ((GradientDrawable)gradient).setColors(new int[]{99,99});
  CapsuleStyle.gradient(view,33,44,40);
  check(((GradientDrawable)gradient).getColors()[0]==33,"native mutation repaired");
  view.setBackground(new Drawable()); CapsuleStyle.gradient(view,33,44,40);
  check(view.getBackground()==gradient,"native replacement repaired");
  CapsuleStyle.restoreGradient(view);
  check(view.getBackground()==original && !view.getClipToOutline(),"original background/clip restored");
  Drawable nextOriginal=new Drawable(); view.setBackground(nextOriginal);
  CapsuleStyle.gradient(view,1,2,30); CapsuleStyle.restoreGradient(view);
  check(view.getBackground()==nextOriginal,"new native background captured after restore");
  CapsuleStyle.solid(view,0xff123456,50); Drawable solid=view.getBackground(); writes=view.backgrounds;
  for(int i=0;i<100;i++)CapsuleStyle.solid(view,0xff123456,50);
  check(view.getBackground()==solid && view.backgrounds==writes,"solid drawable reused");
  CapsuleStyle.gradient(view,1,2,30); CapsuleStyle.solid(view,0xff654321,25);
  check(view.getBackground()==solid && ((GradientDrawable)solid).getColor().getDefaultColor()==0xff654321,"gradient to solid");
  CapsuleStyle.solid(view,0,30); check(view.getBackground()==null,"transparent clears generic background");
  Drawable nativeOriginal=new Drawable(); NativeCard nativeCard=new NativeCard(); nativeCard.setBackground(nativeOriginal);
  CapsuleStyle.solid(nativeCard,0x80123456,30); Drawable nativeSolid=nativeCard.getBackground();
  int nativeWrites=nativeCard.backgrounds;
  for(int i=0;i<100;i++)CapsuleStyle.solid(nativeCard,0x80123456,30);
  check(nativeCard.sets==1 && nativeCard.color==0,"solid clears native CardView backing once");
  check(nativeCard.backgrounds==nativeWrites && nativeSolid instanceof GradientDrawable && ((GradientDrawable)nativeSolid).getColor().getDefaultColor()==0x80123456,"solid GradientDrawable reused across identical calls with ARGB alpha intact");
  nativeSolid.setAlpha(128);
  check(CapsuleStyle.needsGradientRepair(nativeCard),"needsGradientRepair detects altered alpha on solid drawable");
  CapsuleStyle.solid(nativeCard,0x80123456,30);
  check(nativeSolid.getAlpha()==255,"solid alpha fade mutation repaired while preserving ARGB fill");
  nativeCard.setBackground(null);
  check(CapsuleStyle.needsGradientRepair(nativeCard),"needsGradientRepair detects detached solid background");
  CapsuleStyle.solid(nativeCard,0x80123456,30);
  check(nativeCard.getBackground()==nativeSolid,"detached solid background is repaired");
  CapsuleStyle.solid(nativeCard,0x80445566,30);
  check(((GradientDrawable)nativeCard.getBackground()).getColor().getDefaultColor()==0x80445566,"solid GradientDrawable tracks later color updates");
  CapsuleStyle.restoreGradient(nativeCard);
  check(nativeCard.getBackground()==nativeOriginal,"restoreGradient restores original native background on CardView");
  int builds=SemBlurInfo.builds;
  check(CapsuleStyle.blur(view,30,42),"blur supported"); int sets=view.blurSets;
  for(int i=0;i<100;i++)CapsuleStyle.blur(view,30,42);
  check(SemBlurInfo.builds==builds+1,"one blur build for unchanged style");
  check(!getter || view.blurSets==sets,"live blur getter avoids duplicate setter");
  view.semSetBlurInfo(new SemBlurInfo()); CapsuleStyle.blur(view,30,42);
  check(view.blurSets==(getter?sets+2:sets+102),"native blur replacement repaired");
  CapsuleStyle.blur(view,31,42); check(SemBlurInfo.builds==builds+2,"radius invalidates blur");
  CapsuleStyle.clearBlur(view); sets=view.blurSets; CapsuleStyle.clearBlur(view);
  check(!getter || view.blurSets==sets,"already clear blur skipped only with getter");
  CapsuleStyle.blur(view,31,42); check(SemBlurInfo.builds==builds+2,"re-enable reuses blur object");

  // OneUiBlurSpec / CapsuleStyle.glass checks (before failingGetter flips static blurGetterFailed)
  View singleGlass=new View();
  CapsuleStyle.glass(singleGlass,0xeb1477ff,0xeb1477ff,42f);
  check(singleGlass.inspectBlur()!=null && singleGlass.inspectBlur().radius==92 && singleGlass.inspectBlur().bgColor==0xcb1477ff,"single-color glass tints SemBlurInfo directly within recalibrated 16-100px range");
  check(singleGlass.getBackground()!=null && !(singleGlass.getBackground() instanceof GradientDrawable) && singleGlass.getForeground() instanceof GradientDrawable,"single-color glass preserves BackgroundBlurDrawable and adds transparent glass sheen foreground");
  CapsuleStyle.glass(singleGlass,0x261477ff,0x261477ff,42f);
  check(singleGlass.inspectBlur().radius==16 && singleGlass.inspectBlur().bgColor==0x401477ff,"min slider sets 16px blur radius and 25% min tint alpha");
  View glassView=new View();
  CapsuleStyle.glass(glassView,0x99ffea00,0x999d4edd,66,42f,1.0f,true);
  check(glassView.inspectBlur()!=null && glassView.inspectBlur().radius==66 && glassView.inspectBlur().bgColor==0,"decoupled 2-stop glass applies 66px blur at default 60%");
  check(glassView.inspectBlur().minY==16.0f && glassView.inspectBlur().maxY==236.0f && glassView.inspectBlur().sat==0.38f && glassView.inspectBlur().curve==0.0f,"glass uses vivid +0.38 saturation linear color curve in light mode");
  checkForegroundGradient(glassView,0x99ffea00,0x999d4edd,"decoupled 2-stop glass preserves 60% (0x99) tint opacity while keeping BackgroundBlurDrawable");
  glassView.getResources().config.uiMode=32;
  CapsuleStyle.glass(glassView,0xd9ffea00,0xd99d4edd,100,42f,1.0f,true);
  check(glassView.inspectBlur().radius==100 && glassView.inspectBlur().minY==12.0f && glassView.inspectBlur().maxY==226.0f,"100% blur sets 100px max radius with vivid dark curve (12..226)");
  checkForegroundGradient(glassView,0xd9ffea00,0xd99d4edd,"max 85% tint opacity preserves vivid 0xd9 alpha");
  View nestedGlass=new View(); nestedGlass.parent=glassView;
  CapsuleStyle.glass(nestedGlass,0xff112233,0xff445566,42f);
  check(nestedGlass.inspectBlur()==null,"nested hosts do not stack blur material");
  CapsuleStyle.releaseBlur(glassView);
  check(!getter || glassView.inspectBlur()==null,"releaseBlur clears owned blur");

  View failingGetter=new View();failingGetter.failGetter=true;
  check(CapsuleStyle.blur(failingGetter,30,42),"throwing getter falls back to setter");
  int beforeFallback=failingGetter.blurSets;
  check(CapsuleStyle.blur(failingGetter,30,42) && failingGetter.blurSets==beforeFallback+1,"failed getter uses conservative reapply");
  Field blurGetterFailedField=CapsuleStyle.class.getDeclaredField("blurGetterFailed");
  blurGetterFailedField.setAccessible(true);
  blurGetterFailedField.setBoolean(null, false);

  Field config=NowBarHook.class.getDeclaredField("sConfig");config.setAccessible(true);
  hookField("sAdapter").set(null, OneUi9Adapter.INSTANCE);
  ConfigManager.Config disabled=new ConfigManager.Config();disabled.masterEnabled=false;config.set(null,disabled);
  Class<?> scheduler=Class.forName("io.github.tavataan.nowbarcolor.NowBarHook$CardUpdate");
  Constructor<?> constructor=scheduler.getDeclaredConstructor(View.class);constructor.setAccessible(true);
  Method request=scheduler.getDeclaredMethod("request");request.setAccessible(true);
  View card=new View(); Object update=constructor.newInstance(card);
  Field dirtyField=scheduler.getDeclaredField("dirty"); dirtyField.setAccessible(true);
  InstanceTags.set(card, "nb_custom_applied", Boolean.TRUE);
  for(int i=0;i<100;i++)request.invoke(update);
  check(card.getViewTreeObserver().listeners.size()==1 && card.invalidations==1 && card.getViewTreeObserver().adds==1,"100 requests coalesced");
  card.getViewTreeObserver().draw();
  check(Boolean.FALSE.equals(InstanceTags.get(card, "nb_custom_applied")) && !dirtyField.getBoolean(update),"one production apply for batch");
  check(card.getViewTreeObserver().listeners.isEmpty(),"no idle polling");
  request.invoke(update); ViewTreeObserver old=card.getViewTreeObserver(); card.detach();
  check(old.listeners.isEmpty(),"detach removes pending listener");
  request.invoke(update);check(old.listeners.isEmpty(),"detached requests not queued");
  card.attach();check(card.getViewTreeObserver().listeners.size()==1,"reattach schedules first draw");
  card.getViewTreeObserver().draw();check(card.getViewTreeObserver().listeners.isEmpty(),"reattach drains once");
  Field applying=scheduler.getDeclaredField("applying");applying.setAccessible(true);applying.setBoolean(update,true);
  request.invoke(update);check(card.getViewTreeObserver().listeners.isEmpty(),"reentrant update suppressed");
  applying.setBoolean(update,false);request.invoke(update);card.getViewTreeObserver().draw();
  check(card.getViewTreeObserver().listeners.isEmpty(),"next update accepted after reentry");
  for(int mode=0;mode<4;mode++) {
   ConfigManager.Config mediaConfig=new ConfigManager.Config();
   mediaConfig.styleMode=(mode%2==1)?ConfigManager.STYLE_BLUR:ConfigManager.STYLE_SOLID;
   mediaConfig.colorMode=(mode>=2)?ConfigManager.MODE_GRADIENT:ConfigManager.MODE_FIXED_COLOR;
   config.set(null,mediaConfig);
   com.samsung.android.app.facewidget.presentation.NowBarMediaCardView music=
    new com.samsung.android.app.facewidget.presentation.NowBarMediaCardView();
   Object mediaUpdate=constructor.newInstance(music); request.invoke(mediaUpdate);
   music.getViewTreeObserver().draw();
   check(music.p1.getBackground()!=null && music.o1.getBackground()==null,"initial media background on p1 only, mode="+mode);
   for(int cycle=0;cycle<5;cycle++) {
    music.l0=true; music.j0=1; music.getViewTreeObserver().draw();
    music.p1.setVisibility(View.GONE);music.o1.setVisibility(View.VISIBLE);
    music.l0=false;music.j0=0;music.getViewTreeObserver().draw();
    check(music.o1.getBackground()==null && music.o1.inspectBlur()==null,"o1 stays transparent during collapse, mode="+mode);
    // Samsung restores p1 visibility after the collapse fade; o1 must remain transparent.
    music.p1.setVisibility(View.VISIBLE);music.getViewTreeObserver().draw();
    check(music.p1.getBackground()!=null && music.o1.getBackground()==null,"late layer switch repaired on p1, mode="+mode);
    music.p1.setBackground(null);music.getViewTreeObserver().draw();
    check(music.p1.getBackground()!=null && music.o1.getBackground()==null,"late native background removal repaired, mode="+mode);
   }
   if(mode>=2) {
    boolean isBlur=(mode%2==1);
    int[] expected=isBlur
     ? mediaConfig.resolveBlurGradientArgbForCategory(ConfigManager.CAT_MEDIA)
     : mediaConfig.resolveGradientArgbForCategory(ConfigManager.CAT_MEDIA);
    int e0=expected[0];
    int e1=expected[1];
    Drawable stableGradient=isBlur?music.p1.getForeground():music.p1.getBackground();
    stableGradient.setAlpha(0);music.getViewTreeObserver().draw();
    if(isBlur)checkForegroundGradient(music.p1,e0,e1,"late alpha mutation without hook");
    else checkGradient(music.p1,e0,e1,"late alpha mutation without hook");
    check((isBlur?music.p1.getForeground():music.p1.getBackground())==stableGradient,"late repair reuses original gradient");
    stableGradient.setTint(0);music.getViewTreeObserver().draw();
    if(isBlur)checkForegroundGradient(music.p1,e0,e1,"late transparent tint without hook");
    else checkGradient(music.p1,e0,e1,"late transparent tint without hook");
    ((GradientDrawable)stableGradient).setColor(0);music.getViewTreeObserver().draw();
    if(isBlur)checkForegroundGradient(music.p1,e0,e1,"late transparent color without hook");
    else checkGradient(music.p1,e0,e1,"late transparent color without hook");
    music.p1.setBackgroundTintList(new ColorStateList(0));music.getViewTreeObserver().draw();
    if(isBlur)checkForegroundGradient(music.p1,e0,e1,"late view tint without hook");
    else checkGradient(music.p1,e0,e1,"late view tint without hook");
    int identicalFrames=music.p1.backgrounds+music.p1.blurSets;
    for(int unchanged=0;unchanged<100;unchanged++) {
     stableGradient.setTintList(null);stableGradient.setColorFilter(null);stableGradient.setAlpha(255);
     music.getViewTreeObserver().draw();
    }
    check(music.p1.backgrounds+music.p1.blurSets==identicalFrames,"unchanged native setters do not restyle gradient");
    for(int transition=0;transition<5;transition++) {
     music.l0=true;music.j0=1;music.getViewTreeObserver().draw();
     stableGradient.setAlpha(0);stableGradient.setTint(0);
     music.l0=false;music.j0=0;music.getViewTreeObserver().draw();
     if(isBlur)checkForegroundGradient(music.p1,e0,e1,"collapse after mutation while expanded");
     else checkGradient(music.p1,e0,e1,"collapse after mutation while expanded");
    }
   }
   int invalidations=music.invalidations;
   int backgrounds=music.p1.backgrounds+music.o1.backgrounds;
   int blurWrites=music.p1.blurSets+music.o1.blurSets;
   for(int frame=0;frame<100;frame++)music.getViewTreeObserver().draw();
   check(music.invalidations==invalidations,"media observer schedules no idle frames");
   check(music.p1.backgrounds+music.o1.backgrounds==backgrounds && music.p1.blurSets+music.o1.blurSets==blurWrites,"stable frames do not restyle media");
   for(int event=0;event<100;event++)request.invoke(mediaUpdate);
   check(music.invalidations==invalidations+1,"persistent media observer still coalesces invalidations");
   music.getViewTreeObserver().draw();
   ViewTreeObserver mediaTree=music.getViewTreeObserver();music.detach();
   check(mediaTree.listeners.isEmpty(),"media listener removed on detach");
   music.attach();music.getViewTreeObserver().draw();
   check(music.getViewTreeObserver().listeners.size()==1 && music.p1.getBackground()!=null,"media reattach reestablishes observer");
  }
  // AOD transparent toggle & synchronized darkAmount transition tests
  ConfigManager.Config defCfg=new ConfigManager.Config();
  check(!defCfg.hideBgOnAod,"hideBgOnAod defaults to false");
  check(!ConfigManager.Config.fromJsonString("{\\\"hideBgOnAod\\\":false}").hideBgOnAod,"hideBgOnAod parses false");
  check(ConfigManager.Config.fromJsonString("{\\\"hideBgOnAod\\\":true}").hideBgOnAod,"hideBgOnAod parses true");
  check(ConfigManager.scaleAlpha(0xff1477ff,0.5f)==0x801477ff,"scaleAlpha scales 50% cleanly");
  check(ConfigManager.scaleAlpha(0xff1477ff,0.0f)==0x001477ff,"scaleAlpha zeros alpha at 0");
  for(int mode=0;mode<4;mode++) {
   boolean isBlur=(mode%2==1);
   boolean isGrad=(mode>=2);
   ConfigManager.Config aodCfg=new ConfigManager.Config();
   aodCfg.styleMode=isBlur?ConfigManager.STYLE_BLUR:ConfigManager.STYLE_SOLID;
   aodCfg.colorMode=isGrad?ConfigManager.MODE_GRADIENT:ConfigManager.MODE_FIXED_COLOR;
   aodCfg.hideBgOnAod=false;
   config.set(null,aodCfg);
   com.samsung.android.app.facewidget.presentation.NowBarMediaCardView cardAod=
    new com.samsung.android.app.facewidget.presentation.NowBarMediaCardView();
   Object uAod=constructor.newInstance(cardAod);
   cardAod.E=1.0f; cardAod.C=true;
   request.invoke(uAod); cardAod.getViewTreeObserver().draw();
   check(cardAod.p1.getBackground()!=null && cardAod.P.getAlpha()==1.0f && cardAod.p1.getElevation()==6f,"hideBgOnAod=false preserves AOD bg/stroke/elevation, mode="+mode);

   aodCfg.hideBgOnAod=true;
   cardAod.E=0.0f; cardAod.C=false;
   request.invoke(uAod); cardAod.getViewTreeObserver().draw();
   check(cardAod.p1.getBackground()!=null && cardAod.P.getAlpha()==1.0f && cardAod.p1.getElevation()==6f,"lockscreen E=0 shows full bg/stroke/elevation, mode="+mode);
   if(isBlur) check(cardAod.p1.inspectBlur()!=null && cardAod.p1.getBackground().getAlpha()==255,"lockscreen blur at 255 alpha, mode="+mode);

   cardAod.E=0.5f; cardAod.C=true;
   cardAod.getViewTreeObserver().draw();
   check(Math.abs(cardAod.P.getAlpha()-0.5f)<0.02f,"50% darkAmount fades border stroke alpha harmoniously, mode="+mode);
   check(Math.abs(cardAod.p1.getElevation()-3.0f)<0.05f,"50% darkAmount scales elevation harmoniously, mode="+mode);
   if(isBlur) {
    check(cardAod.p1.inspectBlur()!=null && Math.abs(cardAod.p1.getBackground().getAlpha()-128)<=1,"50% darkAmount fades blur drawable alpha harmoniously, mode="+mode);
   }

   cardAod.E=1.0f;
   cardAod.getViewTreeObserver().draw();
   check(cardAod.p1.getBackground()==null && cardAod.p1.inspectBlur()==null && cardAod.p1.getForeground()==null,"full AOD clears fill, blur, and foreground completely, mode="+mode);
   check(cardAod.P.getAlpha()==0.0f && cardAod.p1.getElevation()==0.0f,"full AOD hides border stroke and zeroes elevation, mode="+mode);

   cardAod.C=false; cardAod.E=0.5f;
   cardAod.getViewTreeObserver().draw();
   check(cardAod.p1.getBackground()!=null && Math.abs(cardAod.P.getAlpha()-0.5f)<0.02f,"wake 0.5 restores faded background and stroke, mode="+mode);
   if(isBlur) check(cardAod.p1.inspectBlur()!=null && Math.abs(cardAod.p1.getBackground().getAlpha()-128)<=1,"wake 0.5 restores blur at 50% alpha, mode="+mode);

   cardAod.E=0.0f;
   cardAod.getViewTreeObserver().draw();
   check(cardAod.p1.getBackground()!=null && cardAod.P.getAlpha()==1.0f && cardAod.p1.getElevation()==6f,"wake complete restores full bg/stroke/elevation, mode="+mode);
   if(isBlur) check(cardAod.p1.inspectBlur()!=null && cardAod.p1.getBackground().getAlpha()==255,"wake complete restores 255 blur alpha, mode="+mode);

   cardAod.M=false;
   cardAod.getViewTreeObserver().draw();
   check(cardAod.p1.getBackground()==null && cardAod.p1.inspectBlur()==null && cardAod.p1.getElevation()==0f,"ViewMode.AOD forces transparent pill, mode="+mode);

   cardAod.M=true; cardAod.E=1.0f;
   cardAod.getViewTreeObserver().draw();
   aodCfg.getCategory(ConfigManager.CAT_MEDIA).enabled=false;
   request.invoke(uAod); cardAod.getViewTreeObserver().draw();
   check(cardAod.P.getAlpha()==1.0f && cardAod.p1.getElevation()==6f,"disabled category restores border and elevation cleanly, mode="+mode);
  }
  config.set(null,disabled);
  Method part=NowBarHook.class.getDeclaredMethod("notificationPart",String.class,int.class);part.setAccessible(true);
  check(part.invoke(null,"0|com.clock|4660|flashlight|uid",3).equals("flashlight"),"notification tag");
  check(part.invoke(null,"malformed",2).equals(""),"malformed notification");
  check(part.invoke(null,"0|pkg||",3).equals(""),"empty notification tag");
  android.os.Handler main=new android.os.Handler(android.os.Looper.MAIN);
  hookField("sMainHandler").set(null,main);
  hookField("sSysUiContext").set(null,new android.content.Context());
  hookField("sLivePalette").set(null,new WallpaperColorHelper.PaletteResult());
  hookField("sConfigVersion").setInt(null,1);
  Runnable reload=(Runnable)hookField("RELOAD").get(null);
  reload.run(); android.os.Handler io=(android.os.Handler)hookField("sIoHandler").get(null);
  reload.run(); reload.run();
  check(io.pending()==1,"IO queue bounded while read in flight");
  io.one();
  ConfigManager.Config newer=new ConfigManager.Config();newer.masterEnabled=true;
  config.set(null,newer);hookField("sConfigVersion").setInt(null,2);
  main.one();check(config.get(null)==newer,"stale read cannot overwrite newer broadcast");
  main.one();main.one();
  check(io.pending()==1,"one follow-up for accumulated reads");
  io.one();main.one();
  check(!((ConfigManager.Config)config.get(null)).masterEnabled,"latest config read applied");
  main.one();check(main.pending()==0 && io.pending()==0,"IO queue drains without polling");
  // HookMap serialization, version matching, and strict missing/ambiguous null-safety
  HookMap hm = new HookMap(HookMap.SCHEMA_VERSION, 896548000L, "8.9.65.48", 123456789L,
    "com.samsung.android.app.facewidget.presentation.a", "U", "N", "q",
    "com.samsung.android.app.facewidget.utils.NowBarCardStackView", "q",
    "E", "h", "O", "D", "S", "T", "b0", "M", "M", "C", "l0",
    "com.samsung.android.app.facewidget.presentation.NowBarMediaCardView", "m0", "i0",
    "com.samsung.android.app.facewidget.presentation.NowBarBriefCardView", "h0", "e0",
    "com.samsung.android.app.facewidget.presentation.NowBarCardGradientView", "b",
    "com.samsung.android.app.aodservice.common.utils.settings.SettingsHelper", "A", null);
  HookMap roundTrip = HookMap.fromJson(hm.toJson());
  check(roundTrip != null && roundTrip.hasCoreHooks(), "HookMap roundtrip preserves core hooks");
  check(roundTrip.matchesTarget(896548000L, 123456789L), "HookMap matches versionCode + lastUpdateTime");
  check(!roundTrip.matchesTarget(896548001L, 123456789L), "HookMap rejects mismatched versionCode");
  check(!roundTrip.matchesTarget(896548000L, 999L), "HookMap rejects mismatched lastUpdateTime");
  check(roundTrip.totalSlotCount() == 27 && roundTrip.countResolvedSlots() == 27, "HookMap counts all 27 resolved slots");
  check("E".equals(roundTrip.baseShapeMethod) && "b0".equals(roundTrip.baseClearContainerBgMethod)
    && "S".equals(roundTrip.baseSetExpandStateMethod) && "l0".equals(roundTrip.baseExpandField)
    && "M".equals(roundTrip.baseLockscreenModeField) && "C".equals(roundTrip.baseDozingField)
    && "M".equals(roundTrip.baseAodDrawableMethod) && "i0".equals(roundTrip.mediaBlackAodMethod), "HookMap preserves wake, AOD field & drawable hooks");
  HookMap legacyV5 = new HookMap(5, 896548000L, "8.9.65.48", 123456789L,
    "cls.a", "U", "N", "q", "cls.s", "q",
    "E", "h", "O", "D", "S", "T", "b0", "M",
    "cls.m", "m0", "i0", "cls.b", "h0", "e0", "cls.g", "b", "cls.sh", "A", null);
  check(!legacyV5.matchesTarget(896548000L, 123456789L) && legacyV5.baseLockscreenModeField == null && legacyV5.baseDozingField == null, "Legacy schema v5 map triggers rescan for v6 slots");

  // AOD black GradientDrawable clearing, CardView m96 alpha hiding/restoration, and leak inspection
  NativeCard aodBlackCard = new NativeCard();
  CapsuleStyle.solid(aodBlackCard, 0xff224466, 42f);
  GradientDrawable samsungBlackAod = new GradientDrawable();
  samsungBlackAod.setColor(0xff000000);
  samsungBlackAod.setCornerRadius(42f);
  aodBlackCard.setBackground(samsungBlackAod);
  CapsuleStyle.transparent(aodBlackCard);
  check(aodBlackCard.getBackground() == null && aodBlackCard.color == 0, "transparent clears Samsung black GradientDrawable completely");

  NativeCard roundRectCard = new NativeCard();
  Drawable m96 = new Drawable();
  roundRectCard.setBackground(m96);
  roundRectCard.color = 0; // stale transparent ColorStateList
  int setsBefore = roundRectCard.sets;
  CapsuleStyle.transparent(roundRectCard);
  check(roundRectCard.sets > setsBefore && m96.getAlpha() == 0, "transparent forces setCardBackgroundColor(0) and zeroes RoundRectDrawable alpha");
  CapsuleStyle.solid(roundRectCard, 0xff1477ff, 42f);
  check(m96.getAlpha() == 255 && roundRectCard.color == 0 && roundRectCard.getBackground() instanceof GradientDrawable && ((GradientDrawable) roundRectCard.getBackground()).getColor().getDefaultColor() == 0xff1477ff, "wake solid restores RoundRectDrawable alpha and applies GradientDrawable cleanly");
  CapsuleStyle.transparent(roundRectCard);
  check(m96.getAlpha() == 0, "re-entering AOD zeroes RoundRectDrawable alpha again");
  CapsuleStyle.glass(roundRectCard, 0xff1477ff, 0xff1477ff, 42f);
  check(m96.getAlpha() == 255, "wake glass restores hidden alpha cleanly");

  Method inspectLeak = NowBarHook.class.getDeclaredMethod("inspectAodSurfaceLeak", View.class);
  inspectLeak.setAccessible(true);
  ConfigManager.Config aodTestCfg = new ConfigManager.Config();
  aodTestCfg.hideBgOnAod = true;
  config.set(null, aodTestCfg);
  com.samsung.android.app.facewidget.presentation.NowBarMediaCardView leakCard =
    new com.samsung.android.app.facewidget.presentation.NowBarMediaCardView();
  leakCard.E = 1.0f; leakCard.C = true;
  GradientDrawable leakedGd = new GradientDrawable();
  leakedGd.setColor(0xff000000);
  leakCard.setBackground(leakedGd);
  String detectedLeak = (String) inspectLeak.invoke(null, leakCard);
  check(detectedLeak.startsWith("AOD_BG_LEAK:") && detectedLeak.contains("ff000000"), "inspectAodSurfaceLeak flags residual black GradientDrawable with hex color");
  Object leakUpdate = constructor.newInstance(leakCard);
  request.invoke(leakUpdate);
  leakCard.getViewTreeObserver().draw();
  check("clean".equals(inspectLeak.invoke(null, leakCard)), "applyOrRestoreCardBackground clears root AOD black drawable to clean");

  // Media expand/collapse backdrop protection (o1 CardView + in-place m96 mutation + synchronous p1 repaint + expanded tree diagnostics)
  ConfigManager.Config expandCfg = new ConfigManager.Config();
  expandCfg.styleMode = ConfigManager.STYLE_SOLID;
  expandCfg.colorMode = ConfigManager.MODE_FIXED_COLOR;
  expandCfg.globalColor = 0xff1477ff;
  config.set(null, expandCfg);
  int expectedMediaArgb = expandCfg.resolveFinalArgbForCategory(ConfigManager.CAT_MEDIA, null);
  com.samsung.android.app.facewidget.presentation.NowBarMediaCardView expandTestCard =
    new com.samsung.android.app.facewidget.presentation.NowBarMediaCardView();
  NativeCard p1Card = new NativeCard();
  p1Card.setBackground(new Drawable());
  NativeCard o1Card = new NativeCard();
  Drawable o1m96 = new Drawable();
  o1Card.setBackground(o1m96);
  o1Card.setCardBackgroundColor(0xff000000);
  expandTestCard.p1 = p1Card;
  expandTestCard.o1 = o1Card;
  expandTestCard.registerChild("stack_background_cardview", p1Card);
  expandTestCard.registerChild("nowbar_cardview_background", o1Card);
  Object expandUpdate = constructor.newInstance(expandTestCard);
  request.invoke(expandUpdate);
  expandTestCard.getViewTreeObserver().draw();
  check(o1Card.color == 0 && o1Card.getElevation() == 0f
    && p1Card.getBackground() instanceof GradientDrawable
    && ((GradientDrawable) p1Card.getBackground()).getColor().getDefaultColor() == expectedMediaArgb
    && p1Card.getBackground().getAlpha() == 255
    && p1Card.color == 0, "collapsed media clears o1 black fill/elevation and colors p1");

  Method isSettingMode = NowBarHook.class.getDeclaredMethod("isCardInSettingMode", View.class);
  isSettingMode.setAccessible(true);
  expandTestCard.l0 = true;
  expandTestCard.j0 = 1;
  InstanceTags.set(expandTestCard, "nb_expanded", Boolean.FALSE);
  expandTestCard.getViewTreeObserver().draw();
  check(!Boolean.TRUE.equals(isSettingMode.invoke(null, expandTestCard)), "expanded cardState j0=1 is not misclassified as setting mode");
  check(o1Card.color == 0 && o1Card.getElevation() == 0f && expandTestCard.v1.getAlpha() == 0f && expandTestCard.w1.getAlpha() == 0f, "native l0=true and j0=1 keep o1 transparent and shader hidden");
  String expandedDump = (String) hookField("sLastExpandedTreeDump").get(null);
  check(expandedDump != null && expandedDump.contains("NowBarMediaCardView"), "expanded media transition records sLastExpandedTreeDump");

  o1Card.setCardBackgroundColor(0xff000000);
  o1Card.setElevation(6f);
  expandTestCard.getViewTreeObserver().draw();
  check(o1Card.color == 0 && o1Card.getElevation() == 0f && o1Card.getBackground() == o1m96, "MediaLayer detects in-place m96 CardView mutation on o1 while expanded (j0=1) and clears it");

  int stableO1Sets = o1Card.sets;
  for (int f = 0; f < 20; f++) expandTestCard.getViewTreeObserver().draw();
  check(o1Card.sets == stableO1Sets, "expanded transparent o1 incurs zero idle restyles");

  Method handleExpand = NowBarHook.class.getDeclaredMethod("handleExpandTransition", View.class, Boolean.class, boolean.class);
  handleExpand.setAccessible(true);
  expandTestCard.l0 = false;
  expandTestCard.j0 = 0;
  p1Card.setCardBackgroundColor(0xff000000);
  p1Card.getBackground().setAlpha(0);
  handleExpand.invoke(null, expandTestCard, Boolean.FALSE, Boolean.TRUE);
  check(p1Card.getBackground() instanceof GradientDrawable
    && ((GradientDrawable) p1Card.getBackground()).getColor().getDefaultColor() == expectedMediaArgb
    && p1Card.getBackground().getAlpha() == 255
    && p1Card.color == 0 && o1Card.color == 0, "beforeCall collapse transition repaints p1 and restores alpha synchronously");

  expandTestCard.j0 = 2;
  check(Boolean.TRUE.equals(isSettingMode.invoke(null, expandTestCard)), "actual setting cardState j0=2 still triggers setting mode");

  // Regression: hideBgOnAod=true -> AOD -> Wake -> Expand keeps t1, o1, p1 free of black leaks
  NativeCard t1Card = new NativeCard();
  GradientDrawable t1Fg = new GradientDrawable();
  t1Fg.setColor(0xff000000);
  t1Card.setForeground(t1Fg);
  t1Card.setCardBackgroundColor(0xff2b2b2b);
  expandTestCard.t1 = t1Card;
  expandTestCard.registerChild("nowbar_cardview_bgview_for_media_setting", t1Card);
  expandTestCard.j0 = 0;
  expandTestCard.l0 = false;
  expandCfg.hideBgOnAod = true;
  expandTestCard.E = 1.0f;
  expandTestCard.C = true;
  expandTestCard.getViewTreeObserver().draw();
  check(t1Card.getForeground() == null && t1Card.color == 0 && o1Card.color == 0, "hideBgOnAod=true in AOD clears t1 and o1 black fills");

  expandTestCard.E = 0.0f;
  expandTestCard.C = false;
  expandTestCard.getViewTreeObserver().draw();
  expandTestCard.l0 = true;
  expandTestCard.j0 = 1;
  expandTestCard.getViewTreeObserver().draw();
  check(o1Card.color == 0 && t1Card.color == 0 && t1Card.getForeground() == null && p1Card.color == 0 && !(p1Card.getBackground() instanceof GradientDrawable), "wake -> expand with hideBgOnAod=true keeps o1, t1, and p1 transparent");

  Method inspectExpLeak = NowBarHook.class.getDeclaredMethod("inspectMediaExpandedLeak", View.class);
  inspectExpLeak.setAccessible(true);
  check("clean".equals(inspectExpLeak.invoke(null, expandTestCard)), "inspectMediaExpandedLeak reports clean when backdrops are cleared");
  t1Card.setForeground(t1Fg);
  String expLeakDetected = (String) inspectExpLeak.invoke(null, expandTestCard);
  check(expLeakDetected.startsWith("MEDIA_BG_LEAK:"), "inspectMediaExpandedLeak detects opaque t1 foreground leak");
  Method applyBackdropClear = NowBarHook.class.getDeclaredMethod("applyExpandedMediaBackdropClear", View.class);
  applyBackdropClear.setAccessible(true);
  applyBackdropClear.invoke(null, expandTestCard);
  check("clean".equals(inspectExpLeak.invoke(null, expandTestCard)), "applyExpandedMediaBackdropClear removes t1 leak cleanly");

  // Setter-tracked AOD state wins over stale/renamed R8 M/C fields across AOD_Service branches
  expandTestCard.l0 = false;
  expandTestCard.j0 = 0;
  expandTestCard.M = false;
  expandTestCard.C = true;
  InstanceTags.set(expandTestCard, "nb_lockscreen_mode", Boolean.TRUE);
  InstanceTags.set(expandTestCard, "nb_dozing", Boolean.FALSE);
  Method aodProg = NowBarHook.class.getDeclaredMethod("getCardAodProgress", View.class);
  aodProg.setAccessible(true);
  check(((Float) aodProg.invoke(null, expandTestCard)) == 0.0f, "tracked setLockscreenViewMode/setDozing values override stale M/C fields");

  config.set(null, disabled);

  java.util.LinkedHashMap<String, String> st = new java.util.LinkedHashMap<>();
  st.put("baseCardClass", "OK");
  st.put("baseBindMethod", "AMBIGUOUS(2: m1, m2)");
  st.put("baseBlurMethod", "MISSING(0)");
  HookMap partial = new HookMap(HookMap.SCHEMA_VERSION, 896548000L, "8.9.65.48", 123L,
    "cls.a", null, null, "q", null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, st);
  HookMap partialRt = HookMap.fromJson(partial.toJson());
  check(partialRt != null && !partialRt.hasCoreHooks() && partialRt.hasAnyCoreHooks(), "HookMap allows partial core hooks while requiring all core methods for full compatibility");
  check(partialRt.countResolvedSlots() == 2, "HookMap counts partial slots accurately");
  check("AMBIGUOUS(2: m1, m2)".equals(partialRt.getSlotStatus("baseBindMethod", partialRt.baseBindMethod)), "HookMap preserves AMBIGUOUS status");
  check("MISSING(0)".equals(partialRt.getSlotStatus("baseBlurMethod", partialRt.baseBlurMethod)), "HookMap preserves MISSING(0) status");
  check(partialRt.formatDiagnosticsLines().contains("AMBIGUOUS(2: m1, m2)"), "Diagnostics report includes AMBIGUOUS candidates");

  // --- One UI 8.5 (8.9.32.89 / Android 16) Isolated Adapter & R8 Collision Tests ---
  java.util.LinkedHashMap<String, String> st85 = new java.util.LinkedHashMap<>();
  st85.put("baseStateMethod", "OK");
  st85.put("showNotiLockscreenMethod", "OK");
  st85.put("baseClearContainerBgMethod", "N/A (OneUI <9)");
  HookMap hm85 = new HookMap(HookMap.SCHEMA_VERSION, 893289000L, "8.9.32.89", 777L,
    "com.samsung.android.app.facewidget.presentation.a", "Q", "K", "n",
    "com.samsung.android.app.facewidget.utils.NowBarCardStackView", "q",
    "B", "f", "L", "A", "O", "P", null, "J", "D", "u", "l0",
    "com.samsung.android.app.facewidget.presentation.NowBarMediaCardView", "i0", "e0",
    "com.samsung.android.app.facewidget.presentation.NowBarBriefCardView", "c0", "a0",
    "com.samsung.android.app.facewidget.presentation.NowBarCardGradientView", "b",
    "com.samsung.android.app.aodservice.common.utils.settings.SettingsHelper", "H", st85);
  HookMap hm85Rt = HookMap.fromJson(hm85.toJson());
  check(hm85Rt != null && hm85Rt.hasCoreHooks(), "OneUI 8.5 HookMap roundtrip preserves core hooks");
  check(hm85Rt.isSlotNotApplicable("baseClearContainerBgMethod"), "OneUI 8.5 marks baseClearContainerBgMethod N/A");
  check(hm85Rt.totalSlotCount() == 26 && hm85Rt.countResolvedSlots() == 26, "OneUI 8.5 HookMap counts 26/26 applicable slots");
  check(hm85Rt.formatDiagnosticsLines().contains("N/A (OneUI <9)"), "OneUI 8.5 diagnostics prints N/A cleanly");

  check(NowBarAdapterFactory.resolve(null, hm85Rt) == OneUi85Adapter.INSTANCE, "Factory selects OneUi85Adapter for 893289000");
  check(NowBarAdapterFactory.resolve(null, roundTrip) == OneUi9Adapter.INSTANCE, "Factory selects OneUi9Adapter for 896548000");
  HookMap oneUi9Minimal = new HookMap(HookMap.SCHEMA_VERSION, 896000000L, "8.9.60.0", 1L,
    "a", "U", "N", "q", "s", "q", "E", "h", "O", "D", "S", "T", "b0", "M", "M", "C",
    "m", "m0", "i0", "br", "h0", "e0", "g", "b", "sh", "A", null);
  check(NowBarAdapterFactory.resolve(null, oneUi9Minimal) == OneUi9Adapter.INSTANCE, "Factory selects OneUi9Adapter when baseClearContainerBgMethod present");

  Field adapterField = hookField("sAdapter");
  Field hookMapField = hookField("sHookMap");
  Object prevAdapter = adapterField.get(null);
  Object prevHookMap = hookMapField.get(null);
  try {
   ConfigManager.Config solid85 = new ConfigManager.Config();
   solid85.masterEnabled = true;
   solid85.styleMode = ConfigManager.STYLE_SOLID;
   solid85.hideBgOnAod = false;
   solid85.getCategory(ConfigManager.CAT_OTHER_ONGOING).enabled = true;
   solid85.getCategory(ConfigManager.CAT_BRIEF).enabled = true;
   adapterField.set(null, OneUi85Adapter.INSTANCE);
   hookMapField.set(null, hm85Rt);
   config.set(null, solid85);

   com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView ongoing85 =
     new com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView();
   ongoing85.G.setAlpha(1.0f);
   ongoing85.F.setAlpha(1.0f);
   ongoing85.K.setAlpha(1.0f);
   ongoing85.nudge.setAlpha(1.0f);
   ongoing85.l0.setAlpha(1.0f);

   Method applyCard = NowBarHook.class.getDeclaredMethod("applyOrRestoreCardBackground", View.class);
   applyCard.setAccessible(true);
   applyCard.invoke(null, ongoing85);

   check(ongoing85.G.getAlpha() == 1.0f, "OneUi85Adapter MUST NOT clobber G (normal_content_rootview alpha=0 bug fixed!)");
   check(ongoing85.F.getAlpha() == 1.0f, "OneUi85Adapter MUST NOT clobber F (border stroke)");
   check(ongoing85.K.getBackground() == null && ongoing85.K.getAlpha() == 1.0f, "OneUi85Adapter MUST NOT touch K (NowbarCardSettingView)");
   check(ongoing85.B.getBackground() instanceof GradientDrawable && ((GradientDrawable) ongoing85.B.getBackground()).getCornerRadius() == 48f, "OneUi85Adapter resolves B via getCardViewContainer and radius via getNormalCardRadius");
   check(ongoing85.nudge.getAlpha() == 0.0f && ongoing85.l0.getAlpha() == 0.0f && ongoing85.l0.getVisibility() == View.GONE, "OneUi85Adapter suppresses real nudge_container and gradient_view");

   config.set(null, disabled);
   applyCard.invoke(null, ongoing85);
   check(ongoing85.bCalls == 1 && ongoing85.eCalls == 0, "OneUi85Adapter restore triggers HookMap baseShapeMethod B(), not hardcoded E()");

   config.set(null, solid85);
   com.samsung.android.app.facewidget.presentation.NowBarBriefCardView brief85 =
     new com.samsung.android.app.facewidget.presentation.NowBarBriefCardView();
   brief85.G.setAlpha(1.0f);
   applyCard.invoke(null, brief85);
   check(brief85.G.getAlpha() == 1.0f, "OneUi85Adapter keeps NowBarBriefCardView normal_content_rootview visible");
   check(brief85.briefBg.getBackground() != null, "OneUi85Adapter styles nowbar_cardview_background_for_now_brief");

   config.set(null, disabled);
   applyCard.invoke(null, brief85);
   check(brief85.fCalls == 1 && Math.abs(brief85.lastDark - 0.25f) < 0.001f, "OneUi85Adapter brief restore calls baseProgressBgMethod f(darkAmount)");
   check(brief85.l0Calls == 0 && brief85.eCalls == 0 && brief85.bCalls == 1, "OneUi85Adapter brief restore calls B() cleanly without l0/E");

   // Recalibrated Color Blur (16-100px radius, 25-85% tint opacity), specular border & adaptive contrast
   ConfigManager.Config blurCfg = new ConfigManager.Config();
   check(blurCfg.opacity == 92 && blurCfg.blurIntensity == 60 && blurCfg.blurTintOpacity == 60, "defaults keep Solid opacity=92 and Color Blur at 60%/60%");
   check(OneUiBlurSpec.radiusPxFromPercent(0) == 16 && OneUiBlurSpec.radiusPxFromPercent(60) == 66 && OneUiBlurSpec.radiusPxFromPercent(100) == 100, "blurIntensity maps cleanly onto 16px..100px");
   check(Math.abs(OneUiBlurSpec.previewBlurRadiusPx(66) - 27.72f) < 0.05f, "preview blur scales proportionally without destroying backdrop shapes");
   check(OneUiBlurSpec.tintAlphaFromPercent(60) == 153 && OneUiBlurSpec.clampTintOpacity(5) == 25 && OneUiBlurSpec.clampTintOpacity(99) == 85, "tint opacity clamps to 25%-85% and yields 60% (~0x99)");
   ConfigManager.Config parsedBlur = ConfigManager.Config.fromJsonString(
     "{\\\"opacity\\\":92,\\\"blurIntensity\\\":45,\\\"blurTintOpacity\\\":95}");
   check(parsedBlur.opacity == 92 && parsedBlur.blurIntensity == 45 && parsedBlur.blurTintOpacity == 85, "JSON preserves Solid opacity independently and clamps blurTintOpacity");

   blurCfg.masterEnabled = true;
   blurCfg.styleMode = ConfigManager.STYLE_BLUR;
   blurCfg.colorMode = ConfigManager.MODE_GRADIENT;
   blurCfg.gradientStartColor = 0xFFFFD600; // bright yellow
   blurCfg.gradientEndColor = 0xFF7B1FA2;   // deep purple
   blurCfg.blurIntensity = 60;
   blurCfg.blurTintOpacity = 62;
   blurCfg.getCategory(ConfigManager.CAT_OTHER_ONGOING).enabled = true;
   Drawable origBorder = new Drawable();
   ongoing85.F.setBackground(origBorder);
   android.widget.TextView titleTv = new android.widget.TextView();
   ongoing85.G.addView(titleTv);
   config.set(null, blurCfg);
   applyCard.invoke(null, ongoing85);

   check(ongoing85.B.inspectBlur() != null && ongoing85.B.inspectBlur().radius == 66 && ongoing85.B.inspectBlur().sat == 0.38f, "OneUi85 Color Blur applies 66px radius and +0.38 saturation");
   checkForegroundGradient(ongoing85.B, OneUiBlurSpec.applyTintOpacity(0xFFFFD600, 62), OneUiBlurSpec.applyTintOpacity(0xFF7B1FA2, 62), "yellow-to-purple blur tint preserves vivid 62% foreground gradient");
   check(ongoing85.F.getBackground() != null && ongoing85.F.getBackground() != origBorder, "Blur mode installs diagonal specular border on nowbar_card_border_stroke_view");
   check(titleTv.getTextColors().getDefaultColor() == 0xFFFFFFFF && titleTv.lastShadowRadius > 0f && titleTv.lastShadowColor == OneUiBlurSpec.CONTRAST_SHADOW_COLOR, "yellow-to-purple gradient keeps white text with contrast drop shadow");

   blurCfg.colorMode = ConfigManager.MODE_FIXED_COLOR;
   blurCfg.globalColor = 0xFFFFEB3B; // uniform bright yellow
   blurCfg.blurTintOpacity = 80;
   applyCard.invoke(null, ongoing85);
   check(titleTv.getTextColors().getDefaultColor() == OneUiBlurSpec.DARK_CONTENT_COLOR && titleTv.lastShadowRadius == 0f, "uniform bright yellow switches compatible text to high-contrast charcoal");

   blurCfg.styleMode = ConfigManager.STYLE_SOLID;
   blurCfg.globalColor = 0xFF1E88E5;
   applyCard.invoke(null, ongoing85);
   check(ongoing85.F.getBackground() == origBorder, "switching to Solid restores original Samsung border drawable");
   check(titleTv.getTextColors().getDefaultColor() == 0xFFFFFFFF && titleTv.lastShadowRadius == 0f, "dark solid color restores original white text cleanly");

   // --- One UI 8.0 (8.9.15.39 / SM-S901E) Isolated Adapter, Expand, 5s AOD Wake & Leak Tests ---
   java.util.LinkedHashMap<String, String> st80 = new java.util.LinkedHashMap<>();
   st80.put("baseProgressBgMethod", "N/A (OneUI <8.5)");
   st80.put("baseClearContainerBgMethod", "N/A (OneUI <9)");
   st80.put("mediaForegroundMethod", "N/A (OneUI <8.5)");
   st80.put("briefCardClass", "N/A (OneUI <8.5)");
   st80.put("briefBgColorMethod", "N/A (OneUI <8.5)");
   st80.put("briefResetBgMethod", "N/A (OneUI <8.5)");
   HookMap hm80 = new HookMap(HookMap.SCHEMA_VERSION, 891539000L, "8.9.15.39", 808L,
     "com.samsung.android.app.facewidget.presentation.a", "M", "G", "l",
     "com.samsung.android.app.facewidget.utils.NowBarCardStackView", "m",
     "A", null, "H", "z", "K", "L", null, "F", "z", "r", "Q",
     "com.samsung.android.app.facewidget.presentation.NowBarMediaCardView", null, "U",
     null, null, null,
     "com.samsung.android.app.facewidget.presentation.NowBarCardGradientView", "b",
     "com.samsung.android.app.aodservice.common.utils.settings.SettingsHelper", "D", st80);
   java.util.Map<String, String> optimizationSymbols = new java.util.LinkedHashMap<>();
   optimizationSymbols.put("applyContent", "renamedContent");
   hm80.withOptimizations(optimizationSymbols);
   optimizationSymbols.put("applyContent", "mutated");
   HookMap hm80Rt = HookMap.fromJson(hm80.toJson());
   check("renamedContent".equals(hm80Rt.optimization("applyContent")),
     "Optimization symbols survive serialization and copy input");
   boolean missingOptimization = false;
   try { hm80Rt.optimization("absent"); }
   catch (IllegalStateException expected) { missingOptimization = true; }
   check(missingOptimization, "Unresolved optimization cannot select an arbitrary method");
   check(hm80Rt != null && hm80Rt.hasCoreHooks(), "OneUI 8.0 HookMap preserves full Core with CardView baseBlurMethod G");
   check(hm80Rt.totalSlotCount() == 21 && hm80Rt.countResolvedSlots() == 21, "OneUI 8.0 HookMap counts 21/21 applicable slots");
   check("Q".equals(hm80Rt.baseExpandField) && "r".equals(hm80Rt.baseDozingField) && "z".equals(hm80Rt.baseLockscreenModeField), "OneUI 8.0 preserves Q/r/z fields cleanly");
   check(NowBarAdapterFactory.resolve(null, hm80Rt) == OneUi80Adapter.INSTANCE, "Factory selects OneUi80Adapter for 891539000");

   com.samsung.android.app.facewidget.presentation.NowBarExternalViewCardView ext80 =
     new com.samsung.android.app.facewidget.presentation.NowBarExternalViewCardView();
   check(NowBarAdapterFactory.resolve(ext80.getClass(), null) == OneUi80Adapter.INSTANCE, "Factory resolves OneUi80Adapter from 8.0 capabilities");

   adapterField.set(null, OneUi80Adapter.INSTANCE);
   hookMapField.set(null, hm80Rt);

   Method readNativeExp = NowBarHook.class.getDeclaredMethod("readNativeExpandedState", View.class);
   readNativeExp.setAccessible(true);
   check(Boolean.FALSE.equals(readNativeExp.invoke(null, ext80)), "OneUI 8.0 reads boolean Q field instead of Kotlin Lazy l0 Object");
   ext80.Q = true;
   check(Boolean.TRUE.equals(readNativeExp.invoke(null, ext80)), "OneUI 8.0 reflects Q=true expand state");
   ext80.Q = false;

   ConfigManager.Config aod80 = new ConfigManager.Config();
   aod80.masterEnabled = true;
   aod80.hideBgOnAod = true;
   aod80.getCategory(ConfigManager.CAT_BRIEF).enabled = true;
   config.set(null, aod80);
   InstanceTags.set(ext80, "nb_dozing", Boolean.TRUE);
   ext80.z = true;
   ext80.r = false;
   ext80.t = 0.0f;
   check(((Float) aodProg.invoke(null, ext80)) == 0.0f, "OneUI 8.0 live baseDozingField r=false overrides stale nb_dozing=true after >5s wake");
   ext80.r = true;
   InstanceTags.set(ext80, "nb_dozing", Boolean.FALSE);
   InstanceTags.set(ext80, "nb_doze_zero_since", System.nanoTime() - 300_000_000L);
   check(((Float) aodProg.invoke(null, ext80)) == 1.0f, "OneUI 8.0 live baseDozingField r=true enters AOD even when colorStateLiveData mutated r directly");
   ext80.r = false;
   check(((Float) aodProg.invoke(null, ext80)) == 0.0f, "OneUI 8.0 wakes immediately back to vis=1 when r becomes false");

   blurCfg.styleMode = ConfigManager.STYLE_BLUR;
   blurCfg.colorMode = ConfigManager.MODE_GRADIENT;
   blurCfg.gradientStartColor = 0xFFFFD600;
   blurCfg.gradientEndColor = 0xFF7B1FA2;
   blurCfg.blurIntensity = 100;
   blurCfg.blurTintOpacity = 85;
   blurCfg.getCategory(ConfigManager.CAT_BRIEF).enabled = true;
   config.set(null, blurCfg);
   ext80.Q = false;
   handleExpand.invoke(null, ext80, Boolean.FALSE, Boolean.FALSE);
   ext80.getViewTreeObserver().draw();
   check(ext80.u.getAlpha() == 0.0f && ext80.v.getAlpha() == 0.0f && ext80.f0.getAlpha() == 0.0f, "OneUI 8.0 AI_BRIEF card suppresses guidingBg u, guidingEffect v, and gradient f0");
   checkForegroundGradient(ext80.x, OneUiBlurSpec.applyTintOpacity(0xFFFFD600, 85), OneUiBlurSpec.applyTintOpacity(0xFF7B1FA2, 85), "OneUI 8.0 applies custom glass style on CardView x");
   ext80.x.semSetBlurInfo(new SemBlurInfo());
   ext80.getViewTreeObserver().draw();
   check(!getter || (ext80.x.inspectBlur() != null && ext80.x.inspectBlur().radius == 100), "MediaLayer detects native SemBlurInfo overwrite and restores custom blur on pre-draw");

   config.set(null, disabled);
   applyCard.invoke(null, ext80);
   check(ext80.aCalls == 1 && ext80.u.getAlpha() == 1.0f && ext80.v.getAlpha() == 1.0f, "OneUi80Adapter restore triggers shape refresh A() and restores u/v cleanly");

   // Action button MaterialCardView (ongoing_sec_action_bg) must not trigger false AOD_BG_LEAK
   Drawable actionFg = new Drawable();
   actionFg.setAlpha(255);
   ongoing85.actionBg.setForeground(actionFg);
   CapsuleStyle.transparent(ongoing85.B);
   check("clean".equals(inspectLeak.invoke(null, ongoing85)), "inspectAodSurfaceLeak ignores ongoing_sec_action_bg action button MaterialCardView");
   GradientDrawable realCardLeak = new GradientDrawable();
   realCardLeak.setColor(0xff000000);
   ongoing85.B.setBackground(realCardLeak);
   check(((String) inspectLeak.invoke(null, ongoing85)).startsWith("AOD_BG_LEAK:"), "inspectAodSurfaceLeak still catches opaque nowbar_cardview_background leak");

   // --- MODE_IMAGE (Custom Capsule Photos, Legibility Scrim, Contrast, Security & AOD Dim) ---
   ConfigManager.Config rawImg = new ConfigManager.Config();
   rawImg.colorMode = ConfigManager.MODE_IMAGE;
   rawImg.imageRev = 8888L;
   rawImg.imageStyle = 99;
   rawImg.imageBlurPercent = 250;
   rawImg.imageScrimPercent = 120;
   rawImg.imageScrimMode = 77;
   rawImg.imageDuotonePreset = -5;
   rawImg.imageDomColor = 0x11FF6600;
   rawImg.imageLuma = 310;
   ConfigManager.Config parsedImg = ConfigManager.Config.fromJsonString(rawImg.toJsonString());
   check(parsedImg.colorMode == ConfigManager.MODE_IMAGE && parsedImg.imageRev == 8888L, "MODE_IMAGE JSON roundtrip preserves mode and revision");
   check(parsedImg.imageStyle == ConfigManager.clampImageStyle(99)
     && parsedImg.imageBlurPercent == ConfigManager.clampImageBlurPercent(250)
     && parsedImg.imageScrimPercent == ConfigManager.clampImageScrimPercent(120)
     && parsedImg.imageScrimMode == ConfigManager.clampScrimMode(77)
     && parsedImg.imageDuotonePreset == ConfigManager.clampDuotonePreset(-5),
     "MODE_IMAGE JSON roundtrip clamps style, blur, scrim, mode, and duotone preset");
   check(parsedImg.imageScrimPercent == 80 && ConfigManager.clampImageScrimPercent(-5) == 0, "image scrim clamps cleanly to 0%-80%");
   check(parsedImg.imageDomColor == 0xFFFF6600 && parsedImg.imageLuma == 255, "MODE_IMAGE JSON preserves opaque dominant color and clamped luma");

   ConfigManager.Config unbakedImg = new ConfigManager.Config();
   unbakedImg.colorMode = ConfigManager.MODE_IMAGE;
   unbakedImg.imageRev = 0L;
   check(!unbakedImg.isImageActiveForCategory(ConfigManager.CAT_MEDIA) && unbakedImg.resolveImageSlotForCategory(ConfigManager.CAT_MEDIA) == null, "unbaked MODE_IMAGE (rev=0) stays inactive until image picked");
   check(parsedImg.isImageActiveForCategory(ConfigManager.CAT_MEDIA) && "global".equals(parsedImg.resolveImageSlotForCategory(ConfigManager.CAT_MEDIA)), "active global MODE_IMAGE resolves slot 'global'");

   ConfigManager.Config perCatImg = new ConfigManager.Config();
   perCatImg.colorMode = ConfigManager.MODE_FIXED_COLOR;
   ConfigManager.CategoryConfig mediaImgCc = perCatImg.getCategory(ConfigManager.CAT_MEDIA);
   mediaImgCc.useCustomColor = true;
   mediaImgCc.customColorMode = ConfigManager.MODE_IMAGE;
   mediaImgCc.customImageRev = 999L;
   mediaImgCc.customImageDomColor = 0xFF00AAFF;
   mediaImgCc.customImageLuma = 240;
   mediaImgCc.customImageScrimPercent = 80;
   mediaImgCc.customImageScrimMode = ConfigManager.SCRIM_UNIFORM;
   check(perCatImg.isImageActiveForCategory(ConfigManager.CAT_MEDIA) && "cat_media".equals(perCatImg.resolveImageSlotForCategory(ConfigManager.CAT_MEDIA)), "per-category MODE_IMAGE resolves cat_media slot");
   check(!perCatImg.isImageActiveForCategory(ConfigManager.CAT_OTHER_ONGOING) && perCatImg.resolveImageSlotForCategory(ConfigManager.CAT_OTHER_ONGOING) == null, "other categories stay unaffected when only Media overrides image");
   check(perCatImg.resolveBaseRgbForCategory(ConfigManager.CAT_MEDIA, null) == 0xFF00AAFF, "MODE_IMAGE resolves dominant color as category base RGB fallback");

   int noScrimLight = OneUiBlurSpec.computeImageContrastArgb(240, 0, ConfigManager.SCRIM_UNIFORM);
   check(noScrimLight == 0xFFF0F0F0 && OneUiBlurSpec.needsDarkForeground(noScrimLight, noScrimLight, false), "bright 0%-scrim photo triggers dark foreground contrast");
   int heavyScrimLight = OneUiBlurSpec.computeImageContrastArgb(240, 80, ConfigManager.SCRIM_UNIFORM);
   check(heavyScrimLight == 0xFF303030 && !OneUiBlurSpec.needsDarkForeground(heavyScrimLight, heavyScrimLight, false), "80% scrim darkens bright photo enough for crisp white foreground");
   int gradScrimContrast = OneUiBlurSpec.computeImageContrastArgb(200, 40, ConfigManager.SCRIM_GRADIENT);
   int uniScrimContrast = OneUiBlurSpec.computeImageContrastArgb(200, 40, ConfigManager.SCRIM_UNIFORM);
   check((gradScrimContrast & 0xFF) > (uniScrimContrast & 0xFF), "reading gradient computes lighter average darkening factor than uniform scrim");
   check(OneUiBlurSpec.blendRgb(0xFF000000, 0xFFFFFFFF, 0.5f) == 0xFF808080, "blendRgb mid-point blends RGB channels cleanly");
   check(OneUiBlurSpec.createTintedSpecularBorderShader(0f, 0f, 400f, 100f, 0xFFFF5500, 1.0f) != null, "createTintedSpecularBorderShader builds gradient cleanly");

   check("global".equals(CapsuleImageProcessor.sanitizeSlot("global")), "sanitizeSlot allows global");
   check("cat_media".equals(CapsuleImageProcessor.sanitizeSlot("  CAT_media ")), "sanitizeSlot normalizes valid category slot");
   check(CapsuleImageProcessor.sanitizeSlot("../secret") == null
     && CapsuleImageProcessor.sanitizeSlot("cat/a") == null
     && CapsuleImageProcessor.sanitizeSlot("cat_") == null
     && CapsuleImageProcessor.sanitizeSlot("") == null
     && CapsuleImageProcessor.sanitizeSlot(null) == null,
     "sanitizeSlot rejects path traversal and invalid slots");
   int[] cyberPair = CapsuleImageProcessor.resolveDuotoneColors(ConfigManager.DUOTONE_CYBER, 0, 0);
   check(cyberPair != null && cyberPair.length == 2 && cyberPair[0] == 0xFF160B33 && cyberPair[1] == 0xFF00E5FF, "resolveDuotoneColors returns Cyber shadow/highlight pair");
   int[] monetPair = CapsuleImageProcessor.resolveDuotoneColors(ConfigManager.DUOTONE_MONET, 0xFF336699, 0xFFFFAA33);
   check(monetPair != null && monetPair.length == 2 && (monetPair[0] >>> 24) == 0xFF && (monetPair[1] >>> 24) == 0xFF && monetPair[0] != monetPair[1], "resolveDuotoneColors derives distinct opaque Monet pair");

   check("content://io.github.tavataan.nowbarcolor.provider/image/global".equals(NowBarConfigProvider.buildImageUri("global").toString()), "buildImageUri builds global URI");
   check("content://io.github.tavataan.nowbarcolor.provider/image/invalid".equals(NowBarConfigProvider.buildImageUri("../etc").toString()), "buildImageUri neutralizes unsafe slot");
   java.io.File testRoot = new java.io.File(HostTests.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
   java.io.File tmpImgDir = java.nio.file.Files.createTempDirectory(testRoot.toPath(), "nb_img_host").toFile();
   tmpImgDir.deleteOnExit();
   android.content.Context imgProviderCtx = new android.content.Context();
   imgProviderCtx.setFilesDir(tmpImgDir);
   boolean badUriRejected = false;
   try { NowBarConfigProvider.resolveSafeImageFile(imgProviderCtx, android.net.Uri.parse("content://io.github.tavataan.nowbarcolor.provider/config")); }
   catch (java.io.FileNotFoundException expected) { badUriRejected = true; }
   check(badUriRejected, "resolveSafeImageFile rejects non-image URI");
   boolean traversalRejected = false;
   try { NowBarConfigProvider.resolveSafeImageFile(imgProviderCtx, android.net.Uri.parse("content://io.github.tavataan.nowbarcolor.provider/image/..")); }
   catch (java.io.FileNotFoundException expected) { traversalRejected = true; }
   check(traversalRejected, "resolveSafeImageFile rejects path traversal segment");
   java.io.File dummyBaked = CapsuleImageProcessor.getBakedImageFile(imgProviderCtx, "global");
   dummyBaked.getParentFile().mkdirs();
   try (java.io.FileOutputStream fos = new java.io.FileOutputStream(dummyBaked)) { fos.write(new byte[]{1, 2, 3, 4}); }
   dummyBaked.deleteOnExit();
   check(dummyBaked.getCanonicalPath().equals(NowBarConfigProvider.resolveSafeImageFile(imgProviderCtx, NowBarConfigProvider.buildImageUri("global")).getCanonicalPath()), "resolveSafeImageFile resolves valid baked image inside capsule_images");

   View imgView = new View();
   Drawable imgOrigBg = new Drawable();
   imgView.setBackground(imgOrigBg);
   CapsuleStyle.image(imgView, null, 0xFFCC4411, 48f, 40, ConfigManager.SCRIM_GRADIENT, 1.0f, true);
   check(imgView.getBackground() instanceof CapsuleImageDrawable && !CapsuleStyle.needsGradientRepair(imgView), "CapsuleStyle.image installs healthy CapsuleImageDrawable");
   imgView.getBackground().setAlpha(0);
   check(CapsuleStyle.needsGradientRepair(imgView), "CapsuleImageDrawable setAlpha(0) triggers needsGradientRepair");
   CapsuleStyle.image(imgView, null, 0xFFCC4411, 48f, 40, ConfigManager.SCRIM_GRADIENT, 1.0f, true);
   check(!CapsuleStyle.needsGradientRepair(imgView) && imgView.getBackground().getAlpha() == 255, "CapsuleStyle.image repairs alpha back to 255");
   imgView.getBackground().setTint(0);
   check(CapsuleStyle.needsGradientRepair(imgView), "CapsuleImageDrawable setTint(0) triggers needsGradientRepair");
   imgView.setBackgroundTintList(new ColorStateList(0x55000000));
   check(CapsuleStyle.needsGradientRepair(imgView), "native View backgroundTintList triggers needsGradientRepair");
   CapsuleStyle.image(imgView, null, 0xFFCC4411, 48f, 40, ConfigManager.SCRIM_GRADIENT, 1.0f, true);
   check(imgView.getBackgroundTintList() == null && !CapsuleStyle.needsGradientRepair(imgView), "CapsuleStyle.image clears View backgroundTintList");
   CapsuleStyle.restoreGradient(imgView);
   check(imgView.getBackground() == imgOrigBg, "restoreGradient restores original background after MODE_IMAGE");

   adapterField.set(null, OneUi85Adapter.INSTANCE);
   hookMapField.set(null, hm85Rt);
   ConfigManager.Config imgHookCfg = new ConfigManager.Config();
   imgHookCfg.masterEnabled = true;
   imgHookCfg.colorMode = ConfigManager.MODE_IMAGE;
   imgHookCfg.imageRev = 555L;
   imgHookCfg.imageDomColor = 0xFFFFEB3B;
   imgHookCfg.imageLuma = 240;
   imgHookCfg.imageScrimPercent = 0;
   imgHookCfg.imageScrimMode = ConfigManager.SCRIM_UNIFORM;
   imgHookCfg.hideBgOnAod = false;
   imgHookCfg.getCategory(ConfigManager.CAT_OTHER_ONGOING).enabled = true;
   imgHookCfg.getCategory(ConfigManager.CAT_MEDIA).enabled = true;
   config.set(null, imgHookCfg);

   ongoing85.B.setBackground(new Drawable());
   Drawable imgCardBorderOrig = new Drawable();
   ongoing85.F.setBackground(imgCardBorderOrig);
   ongoing85.w = 0.0f;
   InstanceTags.set(ongoing85, "nb_dozing", Boolean.FALSE);
   InstanceTags.set(ongoing85, "nb_lockscreen_mode", Boolean.TRUE);
   applyCard.invoke(null, ongoing85);
   check(ongoing85.B.getBackground() instanceof CapsuleImageDrawable, "NowBarOngoingCardView applies CapsuleImageDrawable in MODE_IMAGE");
   check(ongoing85.F.getBackground() != null && ongoing85.F.getBackground() != imgCardBorderOrig, "MODE_IMAGE installs tinted specular border on border stroke view");
   check(titleTv.getTextColors().getDefaultColor() == OneUiBlurSpec.DARK_CONTENT_COLOR, "0%-scrim bright photo switches compatible card text to dark charcoal");

   imgHookCfg.imageScrimPercent = 60;
   ongoing85.w = 1.0f;
   InstanceTags.set(ongoing85, "nb_dozing", Boolean.TRUE);
   applyCard.invoke(null, ongoing85);
   Field cidVisField = CapsuleImageDrawable.class.getDeclaredField("visibility");
   cidVisField.setAccessible(true);
   check(Math.abs(cidVisField.getFloat(ongoing85.B.getBackground()) - ConfigManager.AOD_IMAGE_DIM_VISIBILITY) < 0.01f, "MODE_IMAGE dims capsule on AOD to 45% visibility for AMOLED protection when hideBgOnAod=false");
   check(titleTv.getTextColors().getDefaultColor() == 0xFFFFFFFF, "60% scrim restores white card text contrast");

   imgHookCfg.hideBgOnAod = true;
   applyCard.invoke(null, ongoing85);
   check(ongoing85.F.getBackground() == imgCardBorderOrig, "hideBgOnAod=true restores original border immediately on AOD");
   check(!(ongoing85.B.getBackground() instanceof CapsuleImageDrawable) || ongoing85.B.getBackground().getAlpha() == 0, "hideBgOnAod=true removes visible image capsule on AOD");

   ongoing85.w = 0.0f;
   InstanceTags.set(ongoing85, "nb_dozing", Boolean.FALSE);
   imgHookCfg.hideBgOnAod = false;
   applyCard.invoke(null, ongoing85);
   check(ongoing85.F.getBackground() != null && ongoing85.F.getBackground() != imgCardBorderOrig, "waking from hideBgOnAod restores specular border");
   imgHookCfg.getCategory(ConfigManager.CAT_OTHER_ONGOING).enabled = false;
   applyCard.invoke(null, ongoing85);
   check(!(ongoing85.B.getBackground() instanceof CapsuleImageDrawable) && ongoing85.F.getBackground() == imgCardBorderOrig, "disabling category restores original card background and border");

   expandTestCard.l0 = false;
   expandTestCard.j0 = 0;
   InstanceTags.set(expandTestCard, "nb_dark_amount", 0.0f);
   InstanceTags.set(expandTestCard, "nb_dozing", Boolean.FALSE);
   InstanceTags.set(expandTestCard, "nb_lockscreen_mode", Boolean.TRUE);
   p1Card.setBackground(new Drawable());
   applyCard.invoke(null, expandTestCard);
   check(p1Card.getBackground() instanceof CapsuleImageDrawable && o1Card.color == 0, "NowBarMediaCardView applies CapsuleImageDrawable on p1 and keeps o1 transparent");
   expandTestCard.l0 = true;
   expandTestCard.j0 = 1;
   applyCard.invoke(null, expandTestCard);
   check(!(p1Card.getBackground() instanceof CapsuleImageDrawable) && o1Card.color == 0, "expanded MediaCardView clears MODE_IMAGE drawable cleanly");

   // Regression: NowBarBatteryCardView with tall root container (> 145dp) must still customize across Solid, Blur, and Image modes
   com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView batteryCard =
     new com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView();
   batteryCard.heightPx = 600; // 200dp at density=3.0
   Drawable batOrigBg = new Drawable();
   Drawable batOrigBorder = new Drawable();
   batteryCard.B.setBackground(batOrigBg);
   batteryCard.F.setBackground(batOrigBorder);
   ConfigManager.Config batCfg = new ConfigManager.Config();
   batCfg.masterEnabled = true;
   batCfg.styleMode = ConfigManager.STYLE_SOLID;
   batCfg.colorMode = ConfigManager.MODE_FIXED_COLOR;
   batCfg.globalColor = 0xFF00897B;
   batCfg.opacity = 100;
   batCfg.getCategory(ConfigManager.CAT_BATTERY).enabled = true;
   config.set(null, batCfg);
   applyCard.invoke(null, batteryCard);
   check(batteryCard.B.getBackground() instanceof GradientDrawable && ((GradientDrawable) batteryCard.B.getBackground()).getColor().getDefaultColor() == 0xFF00897B, "NowBarBatteryCardView applies Solid color even when root height exceeds 145dp");
   check(Math.abs(batteryCard.q1.getAlpha() - 0.28f) < 0.01f, "NowBarBatteryCardView dims battery_progressbar to 28% in Solid mode");

   batCfg.styleMode = ConfigManager.STYLE_BLUR;
   batCfg.colorMode = ConfigManager.MODE_GRADIENT;
   batCfg.gradientStartColor = 0xFF1477FF;
   batCfg.gradientEndColor = 0xFF9D4EDD;
   batCfg.blurIntensity = 60;
   batCfg.blurTintOpacity = 60;
   applyCard.invoke(null, batteryCard);
   check(batteryCard.B.inspectBlur() != null && batteryCard.B.getForeground() instanceof GradientDrawable, "NowBarBatteryCardView applies Color Blur when root height exceeds 145dp");
   check(batteryCard.F.getBackground() != null && batteryCard.F.getBackground() != batOrigBorder, "NowBarBatteryCardView applies specular border in Color Blur");

   batCfg.colorMode = ConfigManager.MODE_IMAGE;
   batCfg.imageRev = 777L;
   batCfg.imageDomColor = 0xFF00BCD4;
   batCfg.imageLuma = 110;
   batCfg.imageScrimPercent = 40;
   batCfg.hideBgOnAod = false;
   applyCard.invoke(null, batteryCard);
   check(batteryCard.B.getBackground() instanceof CapsuleImageDrawable, "NowBarBatteryCardView applies CapsuleImageDrawable in MODE_IMAGE");
   check(Math.abs(batteryCard.q1.getAlpha() - 0.28f) < 0.01f, "NowBarBatteryCardView preserves 28% battery_progressbar alpha in MODE_IMAGE");

   batteryCard.w = 1.0f;
   batteryCard.u = true;
   applyCard.invoke(null, batteryCard);
   check(Math.abs(cidVisField.getFloat(batteryCard.B.getBackground()) - ConfigManager.AOD_IMAGE_DIM_VISIBILITY) < 0.01f, "NowBarBatteryCardView dims MODE_IMAGE capsule to 45% on AOD");
   check(Math.abs(batteryCard.q1.getAlpha() - (0.28f * ConfigManager.AOD_IMAGE_DIM_VISIBILITY)) < 0.01f, "NowBarBatteryCardView scales battery_progressbar alpha cleanly on AOD image dim");

   batCfg.hideBgOnAod = true;
   applyCard.invoke(null, batteryCard);
   check(batteryCard.q1.getAlpha() == 0.0f && !(batteryCard.B.getBackground() instanceof CapsuleImageDrawable), "NowBarBatteryCardView clears background and progress bar when hideBgOnAod=true");

   batteryCard.w = 0.0f;
   batteryCard.u = false;
   batCfg.hideBgOnAod = false;
   applyCard.invoke(null, batteryCard);
   batteryCard.expanded = true;
   applyCard.invoke(null, batteryCard);
   check(!(batteryCard.B.getBackground() instanceof CapsuleImageDrawable) && batteryCard.F.getBackground() == batOrigBorder && batteryCard.q1.getAlpha() == 1.0f, "expanding NowBarBatteryCardView restores original background, border, and progress bar alpha");
  } finally {
   adapterField.set(null, prevAdapter);
   hookMapField.set(null, prevHookMap);
   config.set(null, disabled);
  }

  // Pure Solid (<100% opacity) Regression Tests across Standard Frame-0, Media collapse, Wallpaper & GenUI
  ConfigManager.Config solid50 = new ConfigManager.Config();
  solid50.masterEnabled = true;
  solid50.styleMode = ConfigManager.STYLE_SOLID;
  solid50.colorMode = ConfigManager.MODE_FIXED_COLOR;
  solid50.globalColor = 0xff1477ff;
  solid50.opacity = 50;
  solid50.getCategory(ConfigManager.CAT_OTHER_ONGOING).enabled = true;
  solid50.getCategory(ConfigManager.CAT_MEDIA).enabled = true;
  solid50.getCategory(ConfigManager.CAT_BRIEF).enabled = true;
  solid50.getCategory(ConfigManager.CAT_BATTERY).enabled = true;
  int expectedSolid50Argb = solid50.resolveFinalArgbForCategory(ConfigManager.CAT_OTHER_ONGOING, null);
  check((expectedSolid50Argb >>> 24) == 0x80, "50% solid opacity resolves 0x80 alpha byte");

  Object prevWallpaperPal = hookField("sLivePalette").get(null);
  @SuppressWarnings("unchecked")
  java.util.Set<View> genUiBlurSet = (java.util.Set<View>) hookField("ACTIVE_GENUI_BLUR_VIEWS").get(null);
  @SuppressWarnings("unchecked")
  java.util.Set<View> genUiGlSet = (java.util.Set<View>) hookField("ACTIVE_GENUI_GUIDING_VIEWS").get(null);
  try {
   adapterField.set(null, OneUi85Adapter.INSTANCE);
   config.set(null, solid50);

   // 1. Standard capsule frame-0 with RoundRectCard + Samsung NowBarCardStackView.y(1.0f) -> setAlpha(255)
   com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView stdOpacityCard =
     new com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView();
   RoundRectCard stdBg = new RoundRectCard();
   stdOpacityCard.B = stdBg;
   stdOpacityCard.registerChild("nowbar_cardview_background", stdBg);
   Object stdUpdate = constructor.newInstance(stdOpacityCard);
   request.invoke(stdUpdate);
   stdOpacityCard.getViewTreeObserver().draw(); // Frame 0
   stdBg.getBackground().setAlpha(255); // Simulate Samsung NowBarCardStackView.y(1.0f, card)
   check(stdBg.getBackground() instanceof GradientDrawable, "Standard Frame-0 Pure Solid replaces RoundRectDrawable with GradientDrawable");
   check(((GradientDrawable) stdBg.getBackground()).getColor().getDefaultColor() == expectedSolid50Argb
     && stdBg.getBackground().getAlpha() == 255
     && (stdBg.nativeRoundRect.paintColor >>> 24) == 0,
     "Standard Frame-0 Pure Solid preserves 50% opacity after Samsung setAlpha(255)");

   // Standard Wallpaper Color at 45% opacity
   WallpaperColorHelper.PaletteResult pal50 = new WallpaperColorHelper.PaletteResult();
   pal50.primaryColor = 0xff22aa88;
   hookField("sLivePalette").set(null, pal50);
   solid50.colorMode = ConfigManager.MODE_LOCK_WALLPAPER;
   solid50.wallpaperVariant = ConfigManager.WALLPAPER_PRIMARY;
   solid50.opacity = 45;
   int expectedWall45Argb = ConfigManager.scaleAlpha(0xff22aa88, 0.45f);
   request.invoke(stdUpdate);
   stdOpacityCard.getViewTreeObserver().draw();
   stdBg.getBackground().setAlpha(255);
   check(((GradientDrawable) stdBg.getBackground()).getColor().getDefaultColor() == expectedWall45Argb
     && ((expectedWall45Argb >>> 24) == 0x73),
     "Wallpaper Color Pure Solid at 45% opacity preserves 0x73 ARGB alpha on Frame 0");

   // 2. NowBarMediaCardView at 40% opacity: Initial Frame-0 + Expand -> Animated Collapse (p8 setAlpha 0..255)
   solid50.colorMode = ConfigManager.MODE_FIXED_COLOR;
   solid50.globalColor = 0xff1477ff;
   solid50.opacity = 40;
   int expectedMedia40Argb = solid50.resolveFinalArgbForCategory(ConfigManager.CAT_MEDIA, null);
   check((expectedMedia40Argb >>> 24) == 0x66, "40% media opacity resolves 0x66 alpha byte");
   com.samsung.android.app.facewidget.presentation.NowBarMediaCardView mediaOpacityCard =
     new com.samsung.android.app.facewidget.presentation.NowBarMediaCardView();
   RoundRectCard mediaP1 = new RoundRectCard();
   RoundRectCard mediaO1 = new RoundRectCard();
   mediaOpacityCard.p1 = mediaP1;
   mediaOpacityCard.o1 = mediaO1;
   mediaOpacityCard.registerChild("stack_background_cardview", mediaP1);
   mediaOpacityCard.registerChild("nowbar_cardview_background", mediaO1);
   Object mediaOpacityUpd = constructor.newInstance(mediaOpacityCard);
   request.invoke(mediaOpacityUpd);
   mediaOpacityCard.getViewTreeObserver().draw();
   mediaP1.getBackground().setAlpha(255); // Simulate post-bind stack alpha=1.0
   check(mediaP1.getBackground() instanceof GradientDrawable
     && ((GradientDrawable) mediaP1.getBackground()).getColor().getDefaultColor() == expectedMedia40Argb
     && mediaP1.getBackground().getAlpha() == 255,
     "Media Frame-0 Pure Solid preserves 40% opacity after post-bind setAlpha(255)");

   // Expand media card -> restores RoundRectDrawable cleanly at TRANSPARENT
   mediaOpacityCard.l0 = true;
   mediaOpacityCard.j0 = 1;
   mediaOpacityCard.getViewTreeObserver().draw();
   check(mediaP1.getBackground() == mediaP1.nativeRoundRect && mediaP1.color == 0,
     "Media expand restores native RoundRectDrawable cleanly");

   // Collapse with p8 animation frames: setAlpha(0) -> draw -> setAlpha(128) -> draw -> setAlpha(255) -> draw
   mediaOpacityCard.l0 = false;
   mediaOpacityCard.j0 = 0;
   handleExpand.invoke(null, mediaOpacityCard, Boolean.FALSE, Boolean.TRUE);
   mediaP1.getBackground().setAlpha(0);
   mediaOpacityCard.getViewTreeObserver().draw();
   check(mediaP1.getBackground().getAlpha() == 255, "MediaLayer repairs p8 intermediate setAlpha(0) frame");
   mediaP1.getBackground().setAlpha(128);
   mediaOpacityCard.getViewTreeObserver().draw();
   check(mediaP1.getBackground().getAlpha() == 255, "MediaLayer repairs p8 intermediate setAlpha(128) frame");
   mediaP1.getBackground().setAlpha(255);
   mediaOpacityCard.getViewTreeObserver().draw();
   check(mediaP1.getBackground() instanceof GradientDrawable
     && ((GradientDrawable) mediaP1.getBackground()).getColor().getDefaultColor() == expectedMedia40Argb
     && mediaP1.getBackground().getAlpha() == 255,
     "Media post-collapse retains exact 40% ARGB opacity after final p8 setAlpha(255)");

   // 3. GenUI NowBarBriefCardView non-double-paint verification (Solid & Two-Stop Gradient at 50% opacity)
   Method applyCardOpacity = NowBarHook.class.getDeclaredMethod("applyOrRestoreCardBackground", View.class);
   applyCardOpacity.setAccessible(true);
   solid50.opacity = 50;
   int expectedBrief50Argb = solid50.resolveFinalArgbForCategory(ConfigManager.CAT_BRIEF, null);
   com.samsung.android.app.facewidget.presentation.NowBarBriefCardView genUiBrief =
     new com.samsung.android.app.facewidget.presentation.NowBarBriefCardView();
   RoundRectCard genUiBriefBg = new RoundRectCard();
   genUiBrief.briefBg = genUiBriefBg;
   genUiBrief.registerChild("nowbar_cardview_background_for_now_brief", genUiBriefBg);
   View genUiBlurView = new View();
   genUiBlurView.parent = genUiBrief;
   View genUiGlView = new View();
   genUiGlView.parent = genUiBrief;
   genUiBlurSet.add(genUiBlurView);
   genUiGlSet.add(genUiGlView);
   Method hasAnyGenUi = NowBarHook.class.getDeclaredMethod("hasAnyAttachedGenUiView");
   hasAnyGenUi.setAccessible(true);
   check(Boolean.TRUE.equals(hasAnyGenUi.invoke(null)), "hasAnyAttachedGenUiView detects attached GenUI overlay so Compose BaseStyle yields TRANSPARENT");
   applyCardOpacity.invoke(null, genUiBrief);
   String genUiDiag = " summary=" + hookField("sLastCardSummary").get(null)
     + " glAlpha=" + genUiGlView.getAlpha() + " glBg=" + genUiGlView.getBackground()
     + " blurBg=" + genUiBlurView.getBackground() + " briefBg=" + genUiBriefBg.getBackground();
   check(genUiBriefBg.color == 0 && !(genUiBriefBg.getBackground() instanceof GradientDrawable),
     "Brief briefBg stays transparent when attached GenUI overlay owns pill background:" + genUiDiag);
   check(genUiGlView.getAlpha() == 0.0f && genUiGlView.getBackground() == null,
     "Brief GuidingLight sibling stays hidden in Pure Solid when StyleBox.Blur sibling is attached:" + genUiDiag);
   check(genUiBlurView.getBackground() instanceof GradientDrawable
     && ((GradientDrawable) genUiBlurView.getBackground()).getColor().getDefaultColor() == expectedBrief50Argb
     && genUiBlurView.getBackground().getAlpha() == 255,
     "Brief GenUI blurView renders single clean 50% ARGB Solid layer");

   solid50.colorMode = ConfigManager.MODE_GRADIENT;
   solid50.gradientStartColor = 0xffff6600;
   solid50.gradientEndColor = 0xff3366ff;
   applyCardOpacity.invoke(null, genUiBrief);
   check(genUiGlView.getAlpha() == 0.0f && genUiGlView.getBackground() == null
     && genUiBriefBg.color == 0 && !(genUiBriefBg.getBackground() instanceof GradientDrawable),
     "Two-Stop Gradient also avoids GenUI glView and briefBg double-paint");
   checkGradient(genUiBlurView, ConfigManager.scaleAlpha(0xffff6600, 0.5f), ConfigManager.scaleAlpha(0xff3366ff, 0.5f),
     "Brief GenUI blurView renders Two-Stop Gradient at 50% opacity");

   // 4. NowBarBatteryCardView >145dp Pure Solid at 50% opacity remains intact
   solid50.colorMode = ConfigManager.MODE_FIXED_COLOR;
   solid50.globalColor = 0xff00c853;
   solid50.opacity = 50;
   int expectedBat50Argb = solid50.resolveFinalArgbForCategory(ConfigManager.CAT_BATTERY, null);
   com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView batteryOpacityCard =
     new com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView();
   batteryOpacityCard.heightPx = 600;
   applyCardOpacity.invoke(null, batteryOpacityCard);
   check(batteryOpacityCard.B.getBackground() instanceof GradientDrawable
     && ((GradientDrawable) batteryOpacityCard.B.getBackground()).getColor().getDefaultColor() == expectedBat50Argb,
     "NowBarBatteryCardView preserves 50% Pure Solid styling alongside progressBar");
  } finally {
   genUiBlurSet.clear();
   genUiGlSet.clear();
   hookField("sLivePalette").set(null, prevWallpaperPal);
   adapterField.set(null, prevAdapter);
   hookMapField.set(null, prevHookMap);
   config.set(null, disabled);
  }

  runApi102AndHotReloadTests();

  System.out.println("PASS "+checks+" assertions; blur getter="+getter);
 }

 static class MockPrefs implements SharedPreferences {
  final Map<String,Object> data = new HashMap<>();
  @Override public Map<String,?> getAll(){ return new HashMap<>(data); }
  @Override public String getString(String k, String d){ Object v=data.get(k); return v instanceof String?(String)v:d; }
  @Override public Set<String> getStringSet(String k, Set<String> d){ return d; }
  @Override public int getInt(String k, int d){ Object v=data.get(k); return v instanceof Integer?(Integer)v:d; }
  @Override public long getLong(String k, long d){ Object v=data.get(k); return v instanceof Long?(Long)v:d; }
  @Override public float getFloat(String k, float d){ Object v=data.get(k); return v instanceof Float?(Float)v:d; }
  @Override public boolean getBoolean(String k, boolean d){ Object v=data.get(k); return v instanceof Boolean?(Boolean)v:d; }
  @Override public boolean contains(String k){ return data.containsKey(k); }
  @Override public Editor edit(){
   return new Editor(){
    final Map<String,Object> staged = new HashMap<>(); boolean clearAll=false;
    @Override public Editor putString(String k, String v){ staged.put(k,v); return this; }
    @Override public Editor putStringSet(String k, Set<String> v){ return this; }
    @Override public Editor putInt(String k, int v){ staged.put(k,v); return this; }
    @Override public Editor putLong(String k, long v){ staged.put(k,v); return this; }
    @Override public Editor putFloat(String k, float v){ staged.put(k,v); return this; }
    @Override public Editor putBoolean(String k, boolean v){ staged.put(k,v); return this; }
    @Override public Editor remove(String k){ staged.put(k,null); return this; }
    @Override public Editor clear(){ clearAll=true; return this; }
    @Override public boolean commit(){ apply(); return true; }
    @Override public void apply(){
     if(clearAll) data.clear();
     for(Map.Entry<String,Object> e : staged.entrySet()){
      if(e.getValue()==null) data.remove(e.getKey());
      else data.put(e.getKey(), e.getValue());
     }
    }
   };
  }
  @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
  @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
 }

 static class MockHandle implements XposedInterface.HookHandle {
  final Executable exec;
  XposedInterface.Hooker hooker;
  int unhookCount = 0;
  MockHandle(Executable e, XposedInterface.Hooker h){ exec=e; hooker=h; }
  @Override public Executable getExecutable(){ return exec; }
  @Override public void unhook(){ unhookCount++; }
  @Override public String getId(){ return exec != null ? exec.getName() : null; }
  @Override public XposedInterface.HookHandle replaceHook(XposedInterface.Hooker h){ hooker=h; return this; }
 }

 static class MockChain implements XposedInterface.Chain {
  final Executable exec;
  final Object self;
  final List<Object> args;
  int proceedCalls = 0;
  Object[] lastProceedArgs;
  Object stubReturn;
  Throwable stubThrow;
  MockChain(Executable e, Object s, Object[] a, Object ret, Throwable err){
   exec=e; self=s;
   args = a == null ? Collections.emptyList() : Collections.unmodifiableList(Arrays.asList(a));
   stubReturn=ret; stubThrow=err;
  }
  @Override public Executable getExecutable(){ return exec; }
  @Override public Object getThisObject(){ return self; }
  @Override public List<Object> getArgs(){ return args; }
  @Override public Object getArg(int i){ return args.get(i); }
  @Override public Object proceed() throws Throwable {
   proceedCalls++;
   lastProceedArgs = args.toArray();
   if(stubThrow != null) throw stubThrow;
   return stubReturn;
  }
  @Override public Object proceed(Object[] nextArgs) throws Throwable {
   proceedCalls++;
   lastProceedArgs = nextArgs;
   if(stubThrow != null) throw stubThrow;
   return stubReturn;
  }
  @Override public Object proceedWith(Object thisObj) throws Throwable { return proceed(); }
  @Override public Object proceedWith(Object thisObj, Object[] nextArgs) throws Throwable { return proceed(nextArgs); }
 }

 static class MockXposed implements XposedInterface {
  final List<MockHandle> handles = new ArrayList<>();
  final Map<Executable, MockHandle> byExec = new HashMap<>();
  final Map<String, MockPrefs> remotePrefs = new HashMap<>();
  long properties = XposedInterface.PROP_CAP_REMOTE;
  @Override public String getFrameworkName(){ return "Vector"; }
  @Override public String getFrameworkVersion(){ return "2.2"; }
  @Override public long getFrameworkVersionCode(){ return 220; }
  @Override public long getFrameworkProperties(){ return properties; }
  @Override public XposedInterface.HookBuilder hook(final Executable e){
   return new XposedInterface.HookBuilder(){
    @Override public XposedInterface.HookBuilder setPriority(int p){ return this; }
    @Override public XposedInterface.HookBuilder setExceptionMode(XposedInterface.ExceptionMode m){ return this; }
    @Override public XposedInterface.HookBuilder setId(String id){ return this; }
    @Override public XposedInterface.HookHandle intercept(XposedInterface.Hooker h){
     MockHandle mh = new MockHandle(e, h);
     handles.add(mh);
     byExec.put(e, mh);
     return mh;
    }
   };
  }
  @Override public XposedInterface.HookBuilder hookClassInitializer(Class<?> c){ return hook((Executable)null); }
  @Override public boolean deoptimize(Executable e){ return true; }
  @Override public XposedInterface.Invoker<?, Method> getInvoker(Method m){ return null; }
  @Override public <T> XposedInterface.CtorInvoker<T> getInvoker(Constructor<T> c){ return null; }
  @Override public void log(int p, String tag, String msg){}
  @Override public void log(int p, String tag, String msg, Throwable t){}
  @Override public android.content.pm.ApplicationInfo getModuleApplicationInfo(){ return null; }
  @Override public SharedPreferences getRemotePreferences(String group){
   return remotePrefs.computeIfAbsent(group, k -> new MockPrefs());
  }
  @Override public String[] listRemoteFiles(){ return new String[0]; }
  @Override public android.os.ParcelFileDescriptor openRemoteFile(String n){ return null; }
 }

 static void runApi102AndHotReloadTests() throws Throwable {
  // 1. Direct Boot Safety: NowBarApp, ConfigManager, HookMap & NowBarConfigProvider while CE storage is locked
  android.os.UserManager.unlocked = false;
  try {
   NowBarApp app = new NowBarApp();
   app.onCreate();
   check(app.sharedPrefReads == 0, "Direct Boot: NowBarApp.onCreate never accesses CE SharedPreferences when locked");
   check(!NowBarApp.isUserUnlocked(app), "Direct Boot: isUserUnlocked returns false when locked");
   ConfigManager.Config lockedCfg = ConfigManager.loadFromAppPrefs(app);
   check(lockedCfg != null && app.sharedPrefReads == 0, "Direct Boot: loadFromAppPrefs safely avoids CE SharedPreferences when locked");
   HookMap sampleMap = new HookMap(
     HookMap.SCHEMA_VERSION, 1L, "9.0", 2L, "BaseCard", "bind", "blur", "color",
     "StackView", "refresh", "MediaCard", "fgLight",
     "BriefCard", "briefBg", "briefReset", "GradView", "gradHide", "SettingsHelper", "showNoti");
   check(!HookMap.saveFromApp(app, sampleMap) && app.sharedPrefReads == 0, "Direct Boot: HookMap.saveFromApp skips private prefs while locked");

   NowBarConfigProvider provider = new NowBarConfigProvider();
   provider.attachInfo(app, null);
   check(provider.call("get_config", null, null) == null && app.sharedPrefReads == 0,
     "Direct Boot: NowBarConfigProvider.call(get_config) returns null without touching CE storage while locked");
   boolean openRejected = false;
   try {
    provider.openFile(NowBarConfigProvider.buildImageUri("global"), "r");
   } catch (java.io.FileNotFoundException expected) {
    openRejected = true;
   }
   check(openRejected && app.sharedPrefReads == 0, "Direct Boot: NowBarConfigProvider.openFile throws FileNotFoundException while locked");
  } finally {
   android.os.UserManager.unlocked = true;
  }

  // 2. RemotePreferences load priority ahead of Settings.System / fallback
  MockPrefs remoteCfgPrefs = new MockPrefs();
  ConfigManager.Config remoteExpected = new ConfigManager.Config();
  remoteExpected.globalColor = 0xff123456;
  remoteExpected.styleMode = ConfigManager.STYLE_SOLID;
  remoteExpected.opacity = 77;
  remoteCfgPrefs.edit().putString(ConfigManager.SETTINGS_KEY, remoteExpected.toJsonString()).commit();
  android.content.Context plainCtx = new android.content.Context();
  ConfigManager.Config loadedRemote = ConfigManager.loadFromRemotePreferences(remoteCfgPrefs, plainCtx);
  check(loadedRemote.globalColor == 0xff123456 && loadedRemote.opacity == 77,
    "ConfigManager.loadFromRemotePreferences prioritizes libxposed RemotePreferences");
  ConfigManager.Config loadedFallback = ConfigManager.loadFromRemotePreferences(null, plainCtx);
  check(!loadedFallback.masterEnabled,
    "ConfigManager.loadFromRemotePreferences falls back cleanly to Settings.System when remote prefs are unavailable");

  MockPrefs remoteMapPrefs = new MockPrefs();
  HookMap remoteExpectedMap = new HookMap(
    HookMap.SCHEMA_VERSION, 11L, "9.1", 22L,
    "com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView",
    "B", "updateBlur", "getColor", "Stack", "refresh",
    "com.samsung.android.app.facewidget.presentation.NowBarMediaCardView", "fg",
    "com.samsung.android.app.facewidget.presentation.NowBarBriefCardView", "E", "resetBg",
    "GradView", "hideGrad", "SettingsHelper", "showNoti");
  remoteMapPrefs.edit().putString(HookMap.KEY_JSON, remoteExpectedMap.toJson()).commit();
  HookMap parsedRemoteMap = HookMap.loadFromRemotePrefs(remoteMapPrefs);
  check(parsedRemoteMap != null && parsedRemoteMap.aodVersionCode == 11L && "B".equals(parsedRemoteMap.baseBindMethod),
    "HookMap.loadFromRemotePrefs loads serialized HookMap from libxposed RemotePreferences");

  // 3. libxposed API 102 onModuleLoaded -> onPackageReady + Chain arg rewrite / short-circuit / throwable handling
  final MockXposed mockFw = new MockXposed();
  mockFw.remotePrefs.put(HookMap.PREF_NAME, remoteMapPrefs);
  mockFw.remotePrefs.put(ConfigManager.PREFS_NAME, remoteCfgPrefs);
  final NowBarHook mod = new NowBarHook();
  mod.attachFramework(mockFw, null);

  final Set<ClassLoader> l1Set = (Set<ClassLoader>) hookField("LAYER1_CLASSLOADERS").get(null);
  final Set<ClassLoader> l2Set = (Set<ClassLoader>) hookField("LAYER2_CLASSLOADERS").get(null);
  final Set<ClassLoader> pendingSet = (Set<ClassLoader>) hookField("PENDING_LAYER2_CLASSLOADERS").get(null);
  final List<XposedInterface.HookHandle> handlesList = (List<XposedInterface.HookHandle>) hookField("HOOK_HANDLES").get(null);
  final Set<View> blurViews = (Set<View>) hookField("ACTIVE_GENUI_BLUR_VIEWS").get(null);
  final Set<View> mediaBackdropSet = (Set<View>) hookField("MEDIA_BACKDROP_SURFACES").get(null);

  try {
   l1Set.clear(); l2Set.clear(); pendingSet.clear(); handlesList.clear(); blurViews.clear(); mediaBackdropSet.clear();
   hookField("sLoadClassHooked").set(null, false);
   hookField("sSemBlurHookInstalled").set(null, false);
   hookField("sHotReloaded").set(null, false);
   hookField("sReceiverRegistered").set(null, false);

   // Subprocesses (:screenshot and :provider) must be skipped
   mod.onModuleLoaded(new XposedModuleInterface.ModuleLoadedParam(){
    @Override public boolean isSystemServer(){ return false; }
    @Override public String getProcessName(){ return "com.android.systemui:screenshot"; }
   });
   mod.onPackageReady(new XposedModuleInterface.PackageReadyParam(){
    @Override public String getPackageName(){ return "com.android.systemui"; }
    @Override public android.content.pm.ApplicationInfo getApplicationInfo(){ return null; }
    @Override public boolean isFirstPackage(){ return true; }
    @Override public ClassLoader getDefaultClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public ClassLoader getClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public android.app.AppComponentFactory getAppComponentFactory(){ return null; }
   });
   check(mockFw.handles.isEmpty(), "API 102: com.android.systemui:screenshot subprocess does not install ClassLoader hook");

   mod.onModuleLoaded(new XposedModuleInterface.ModuleLoadedParam(){
    @Override public boolean isSystemServer(){ return false; }
    @Override public String getProcessName(){ return "com.samsung.android.app.aodservice:provider"; }
   });
   mod.onPackageReady(new XposedModuleInterface.PackageReadyParam(){
    @Override public String getPackageName(){ return "com.samsung.android.app.aodservice"; }
    @Override public android.content.pm.ApplicationInfo getApplicationInfo(){ return null; }
    @Override public boolean isFirstPackage(){ return true; }
    @Override public ClassLoader getDefaultClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public ClassLoader getClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public android.app.AppComponentFactory getAppComponentFactory(){ return null; }
   });
   check(mockFw.handles.isEmpty(), "API 102: com.samsung.android.app.aodservice:provider subprocess does not install hooks");

   // Main com.android.systemui installs ClassLoader.loadClass hook
   mod.onModuleLoaded(new XposedModuleInterface.ModuleLoadedParam(){
    @Override public boolean isSystemServer(){ return false; }
    @Override public String getProcessName(){ return "com.android.systemui"; }
   });
   mod.onPackageReady(new XposedModuleInterface.PackageReadyParam(){
    @Override public String getPackageName(){ return "com.android.systemui"; }
    @Override public android.content.pm.ApplicationInfo getApplicationInfo(){ return null; }
    @Override public boolean isFirstPackage(){ return true; }
    @Override public ClassLoader getDefaultClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public ClassLoader getClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public android.app.AppComponentFactory getAppComponentFactory(){ return null; }
   });
   Method loadClassExec = ClassLoader.class.getDeclaredMethod("loadClass", String.class, boolean.class);
   check(mockFw.byExec.containsKey(loadClassExec) && !handlesList.isEmpty(),
     "API 102: main SystemUI hooks ClassLoader.loadClass and tracks HookHandle");

   // Target AOD/FaceWidget package ready installs Layer-1, GenUI & Layer-2/3 hooks without hooking abstract methods
   hookField("sSysUiContext").set(null, plainCtx);
   mod.onPackageReady(new XposedModuleInterface.PackageReadyParam(){
    @Override public String getPackageName(){ return "com.samsung.android.app.aodservice"; }
    @Override public android.content.pm.ApplicationInfo getApplicationInfo(){ return null; }
    @Override public boolean isFirstPackage(){ return true; }
    @Override public ClassLoader getDefaultClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public ClassLoader getClassLoader(){ return HostTests.class.getClassLoader(); }
    @Override public android.app.AppComponentFactory getAppComponentFactory(){ return null; }
   });
   for(MockHandle mh : mockFw.handles){
    check(mh.exec != null && !Modifier.isAbstract(mh.exec.getModifiers()),
      "API 102: no abstract executables hooked: " + mh.exec);
   }

   // Test CardView.setCardBackgroundColor(int) arg rewrite (backdrop -> TRANSPARENT) & short-circuit (pill -> proceed skipped)
   Method cardBgMethod = androidx.cardview.widget.CardView.class.getDeclaredMethod("setCardBackgroundColor", int.class);
   MockHandle cardBgHandle = mockFw.byExec.get(cardBgMethod);
   check(cardBgHandle != null, "API 102: CardView.setCardBackgroundColor(int) hooked");
   com.samsung.android.app.facewidget.presentation.NowBarMediaCardView hookMediaCard =
     new com.samsung.android.app.facewidget.presentation.NowBarMediaCardView();
   androidx.cardview.widget.CardView fakeBackdrop = new androidx.cardview.widget.CardView();
   fakeBackdrop.parent = hookMediaCard;
   hookMediaCard.o1 = fakeBackdrop;
   mediaBackdropSet.add(fakeBackdrop);
   ConfigManager.Config solidActive = new ConfigManager.Config();
   solidActive.masterEnabled = true;
   solidActive.globalColor = 0xff224466;
   hookField("sConfig").set(null, solidActive);

   MockChain backdropChain = new MockChain(cardBgMethod, fakeBackdrop, new Object[]{0xffff0000}, null, null);
   cardBgHandle.hooker.intercept(backdropChain);
   check(backdropChain.proceedCalls == 1 && Integer.valueOf(0).equals(backdropChain.lastProceedArgs[0]),
     "API 102: CardView backdrop hook rewrites setCardBackgroundColor arg to TRANSPARENT");

   androidx.cardview.widget.CardView fakeCustomSurface = new androidx.cardview.widget.CardView();
   fakeCustomSurface.parent = hookMediaCard;
   CapsuleStyle.solid(fakeCustomSurface, 0xff224466, 20f);
   hookMediaCard.l0 = false; hookMediaCard.j0 = 0;
   MockChain customPillChain = new MockChain(cardBgMethod, fakeCustomSurface, new Object[]{0xffff0000}, null, null);
   cardBgHandle.hooker.intercept(customPillChain);
   check(customPillChain.proceedCalls == 0,
     "API 102: CardView collapsed pill hook short-circuits without calling proceed()");

   // Test StyleBox.updateBlur(View, Context, BaseStyle) catches native throwables safely
   Class<?> styleBoxCls = Class.forName("com.samsung.android.genui.kit.nodes.StyleBox");
   Class<?> baseStyleCls = Class.forName("com.samsung.android.genui.model.style.BaseStyle");
   Method updateBlurMethod = styleBoxCls.getDeclaredMethod("updateBlur", View.class, android.content.Context.class, baseStyleCls);
   MockHandle styleBoxHandle = mockFw.byExec.get(updateBlurMethod);
   check(styleBoxHandle != null, "API 102: StyleBox.updateBlur hooked");
   View genUiTarget = new View();
   Object styleBoxInst = styleBoxCls.getDeclaredConstructor().newInstance();
   Object baseStyleInst = baseStyleCls.getDeclaredConstructor().newInstance();
   MockChain throwingBlurChain = new MockChain(
     updateBlurMethod, styleBoxInst, new Object[]{genUiTarget, plainCtx, baseStyleInst},
     null, new RuntimeException("simulated SemBlur failure"));
   styleBoxHandle.hooker.intercept(throwingBlurChain);
   check(blurViews.contains(genUiTarget) && styleBoxInst.equals(InstanceTags.get(genUiTarget, "nb_genui_stylebox")),
     "API 102: StyleBox.updateBlur absorbs native exception and still tracks blurView + styleBox");

   // 4. Full Hot Reload lifecycle: cleanupForHotReload -> onHotReloaded -> unhook + recovery
   android.os.Handler mainH = new android.os.Handler(android.os.Looper.getMainLooper());
   while(mainH.pending() > 0) { mainH.one(); }
   hookField("sReceiverRegistered").set(null, false);
   hookField("sBroadcastReceiver").set(null, null);
   hookField("sConfigObserver").set(null, null);
   hookField("sReduceTransparencyObserver").set(null, null);
   hookField("sWallpaperColorsListener").set(null, null);
   Method ensureListeners = NowBarHook.class.getDeclaredMethod("ensureSystemUiListeners", android.content.Context.class);
   ensureListeners.setAccessible(true);
   ensureListeners.invoke(null, plainCtx);
   while(mainH.pending() > 0) { mainH.one(); }
   check(!plainCtx.receivers.isEmpty() && !plainCtx.getContentResolver().observers.isEmpty(),
     "Hot Reload setup: receiver and ContentObservers registered on Context");

   com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView reloadCard =
     new com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView();
   InstanceTags.set(reloadCard, "nb_dozing", Boolean.FALSE);
   InstanceTags.set(reloadCard, "nb_custom_applied", Boolean.TRUE);
   Class<?> cardUpdCls = Class.forName("io.github.tavataan.nowbarcolor.NowBarHook$CardUpdate");
   Constructor<?> cardUpdCtor = cardUpdCls.getDeclaredConstructor(View.class); cardUpdCtor.setAccessible(true);
   Object cardUpdInst = cardUpdCtor.newInstance(reloadCard);
   InstanceTags.set(reloadCard, "nb_update", cardUpdInst);
   Method reqUpd = cardUpdCls.getDeclaredMethod("request"); reqUpd.setAccessible(true); reqUpd.invoke(cardUpdInst);
   Set<View> cardsSet = (Set<View>) hookField("ACTIVE_CARDS").get(null);
   cardsSet.add(reloadCard);

   final Object[] savedRef = new Object[1];
   boolean hrAllowed = mod.onHotReloading(new XposedModuleInterface.HotReloadingParam(){
    @Override public android.os.Bundle getExtras(){ return new android.os.Bundle(); }
    @Override public void setSavedInstanceState(Object state){ savedRef[0] = state; }
   });
   check(hrAllowed && savedRef[0] instanceof Map, "Hot Reload: onHotReloading returns true and captures JDK-only saved state Map");
   check(plainCtx.receivers.isEmpty() && plainCtx.getContentResolver().observers.isEmpty(),
     "Hot Reload cleanup: unregistered BroadcastReceiver and ContentObservers cleanly");
   check(reloadCard.getViewTreeObserver().listeners.isEmpty() && reloadCard.inspectAttachListeners().isEmpty(),
     "Hot Reload cleanup: detached CardUpdate PreDraw and attach listeners cleanly");
   check(genUiTarget.inspectAttachListeners().isEmpty(),
     "Hot Reload cleanup: detached GenUI attach listeners cleanly");

   // Simulate new ClassLoader initialization and invoke onHotReloaded with oldHookHandles
   final List<XposedInterface.HookHandle> oldHandles = new ArrayList<>(handlesList);
   l1Set.clear(); l2Set.clear(); pendingSet.clear(); handlesList.clear(); cardsSet.clear(); blurViews.clear();
   InstanceTags.clearAll();
   hookField("sHookMap").set(null, null);
   hookField("sConfig").set(null, null);
   hookField("sSysUiContext").set(null, null);
   hookField("sLoadClassHooked").set(null, false);

   mod.onHotReloaded(new XposedModuleInterface.HotReloadedParam(){
    @Override public boolean isSystemServer(){ return false; }
    @Override public String getProcessName(){ return "com.android.systemui"; }
    @Override public android.os.Bundle getExtras(){ return new android.os.Bundle(); }
    @Override public Object getSavedInstanceState(){ return savedRef[0]; }
    @Override public List<XposedInterface.HookHandle> getOldHookHandles(){ return oldHandles; }
   });
   for(XposedInterface.HookHandle oh : oldHandles){
    check(((MockHandle) oh).unhookCount == 1, "Hot Reload: old HookHandle unhooked exactly once");
   }
   while(mainH.pending() > 0) { mainH.one(); }
   check(Boolean.TRUE.equals(hookField("sHotReloaded").get(null)), "Hot Reload: sHotReloaded flag set");
   check(!handlesList.isEmpty() && l1Set.contains(HostTests.class.getClassLoader()) && l2Set.contains(HostTests.class.getClassLoader()),
     "Hot Reload recovery: ClassLoaders re-hooked across Layer-1, GenUI, and Layer-2/3");
   check(cardsSet.contains(reloadCard) && Boolean.TRUE.equals(InstanceTags.get(reloadCard, "nb_custom_applied")),
     "Hot Reload recovery: active cards and nb_custom_applied state restored");
   check(!plainCtx.receivers.isEmpty() && !plainCtx.getContentResolver().observers.isEmpty(),
     "Hot Reload recovery: freshly re-registered SystemUI receivers and observers");

   // 5. One UI 8.0 optimization compatibility: LazyPanel without getExpandedView + inherited onAttachedToWindow,
   //    and NativeCardResourceIds cleanly marking N/A (OneUI <8.5)
   class OneUi80Item {}
   class OneUi80Base {
    public boolean Q;
    public OneUi80Item getItem() { return null; }
    public void onAttachedToWindow() {}
   }
   class OneUi80Card extends OneUi80Base {
    public void a() {}
   }
   java.util.Map<String, String> opt80 = new java.util.LinkedHashMap<>();
   opt80.put("ongoingClass", OneUi80Card.class.getName());
   opt80.put("applyContent", "a");
   java.util.Map<String, String> statuses80 = new java.util.LinkedHashMap<>();
   statuses80.put("optimization.resourceId", HookMap.STATUS_NA_PREFIX + " (OneUI <8.5)");
   HookMap map80 = new HookMap(
     HookMap.SCHEMA_VERSION, "com.samsung.android.app.aodservice", 891539000L, "8.9.15.39", 1L,
     OneUi80Base.class.getName(), "M", "G", "l",
     "Stack", "m",
     "A", null, "H", "z", "K", "L", null, "F",
     "e0", "d0", "Q",
     null, null, null,
     null, null, null,
     null, null,
     null, null,
     statuses80).withOptimizations(opt80);
   LazyPanel lp80 = new LazyPanel(OneUi80Card.class, map80);
   check(lp80.expandedView == null && OneUi80Card.class.getMethod("onAttachedToWindow") != null,
     "One UI 8.0 LazyPanel: tolerates missing getExpandedView() and resolves inherited onAttachedToWindow()");
   NativeCardResourceIds.status = "NOT_INSTALLED";
   NativeCardResourceIds.install(HostTests.class.getClassLoader(), map80);
   check("N/A (OneUI <8.5)".equals(NativeCardResourceIds.status),
     "One UI 8.0 NativeCardResourceIds: sets N/A (OneUI <8.5) cleanly without throwing");

   // 6. CapsuleImageDrawable: SCRIM_GRADIENT restores Paint alpha=255 after 0% scrimPaint.setColor(0)
   CapsuleImageDrawable imgDr = new CapsuleImageDrawable();
   imgDr.getBounds().right = 300;
   imgDr.getBounds().bottom = 100;
   imgDr.configure(null, 0xFF1E88E5, 50f, 0, ConfigManager.SCRIM_GRADIENT, false, 0f, 1.0f);
   imgDr.configure(null, 0xFF1E88E5, 50f, 50, ConfigManager.SCRIM_GRADIENT, false, 0f, 1.0f);
   Field scrimPaintField = CapsuleImageDrawable.class.getDeclaredField("scrimPaint");
   scrimPaintField.setAccessible(true);
   android.graphics.Paint scrimPaint = (android.graphics.Paint) scrimPaintField.get(imgDr);
   check(scrimPaint.getAlpha() == 255 && scrimPaint.getShader() != null,
     "CapsuleImageDrawable: SCRIM_GRADIENT restores Paint alpha=255 and LinearGradient after 0%");

   // 7. Animated GIF/WebP size limit, shared computeCropMatrix, v2.1.0 backward compat, /anim/ URI safety & AOD fallback
   check(CapsuleImageProcessor.isFileSizeWithinAnimatedLimit(1L)
       && CapsuleImageProcessor.isFileSizeWithinAnimatedLimit(CapsuleImageProcessor.MAX_ANIMATED_FILE_BYTES)
       && !CapsuleImageProcessor.isFileSizeWithinAnimatedLimit(0L)
       && !CapsuleImageProcessor.isFileSizeWithinAnimatedLimit(CapsuleImageProcessor.MAX_ANIMATED_FILE_BYTES + 1L),
     "Animated media size limit enforces 1 B .. 4 MB");

   android.graphics.Matrix centeredMat = CapsuleImageProcessor.computeCropMatrix(400, 400, 640, 160, 1.0f, 0.5f, 0.5f);
   float[] matVals = new float[9];
   centeredMat.getValues(matVals);
   check(Math.abs(matVals[0] - 1.6f) < 0.001f && Math.abs(matVals[2]) < 0.01f && Math.abs(matVals[5] - (-240f)) < 0.01f,
     "computeCropMatrix centers 400x400 into 640x160 at zoom=1.0, pan=0.5");

   android.graphics.Matrix zoomedMat = CapsuleImageProcessor.computeCropMatrix(400, 400, 640, 160, 2.0f, 1.0f, 0.0f);
   zoomedMat.getValues(matVals);
   check(Math.abs(matVals[0] - 3.2f) < 0.001f && Math.abs(matVals[2] - (-640f)) < 0.01f && Math.abs(matVals[5]) < 0.01f,
     "computeCropMatrix aligns edges identically at zoom=2.0, panX=1.0, panY=0.0");

   String legacyV210Json = "{\\"masterEnabled\\":true,\\"colorMode\\":3,\\"imageRev\\":999,\\"imageStyle\\":1,\\"categories\\":{\\"media\\":{\\"enabled\\":true,\\"useCustomColor\\":true,\\"customColorMode\\":3,\\"customImageRev\\":555}}}";
   ConfigManager.Config migratedCfg = ConfigManager.Config.fromJsonString(legacyV210Json);
   check(!migratedCfg.imageAnimated
       && Math.abs(migratedCfg.imageCropZoom - 1.0f) < 0.001f
       && Math.abs(migratedCfg.imageCropPanX - 0.5f) < 0.001f
       && Math.abs(migratedCfg.imageCropPanY - 0.5f) < 0.001f
       && !migratedCfg.isImageAnimatedForCategory(ConfigManager.CAT_MEDIA),
     "v2.1.0 JSON without animated/crop keys defaults cleanly to static mode");

   migratedCfg.imageAnimated = true;
   migratedCfg.imageCropZoom = 2.5f;
   migratedCfg.imageCropPanX = 0.25f;
   migratedCfg.imageCropPanY = 0.75f;
   migratedCfg.getCategory(ConfigManager.CAT_MEDIA).useCustomColor = true;
   migratedCfg.getCategory(ConfigManager.CAT_MEDIA).customColorMode = ConfigManager.MODE_IMAGE;
   migratedCfg.getCategory(ConfigManager.CAT_MEDIA).customImageAnimated = true;
   migratedCfg.getCategory(ConfigManager.CAT_MEDIA).customImageCropZoom = 3.0f;
   check(migratedCfg.isImageAnimatedForCategory(ConfigManager.CAT_MEDIA)
       && Math.abs(migratedCfg.resolveImageCropZoomForCategory(ConfigManager.CAT_MEDIA) - 3.0f) < 0.001f,
     "CategoryConfig resolvers return category-specific animated & crop metadata");
   ConfigManager.Config roundTripCfg = ConfigManager.Config.fromJsonString(migratedCfg.toJsonString());
   check(roundTripCfg.imageAnimated
       && Math.abs(roundTripCfg.imageCropZoom - 2.5f) < 0.001f
       && Math.abs(roundTripCfg.imageCropPanX - 0.25f) < 0.001f
       && Math.abs(roundTripCfg.imageCropPanY - 0.75f) < 0.001f,
     "ConfigManager round-trip preserves animated & crop metadata");

   check(ConfigManager.normalizeAnimatedStyle(ConfigManager.IMG_STYLE_BLUR) == ConfigManager.IMG_STYLE_ORIGINAL
       && ConfigManager.normalizeAnimatedStyle(ConfigManager.IMG_STYLE_PIXEL) == ConfigManager.IMG_STYLE_ORIGINAL
       && ConfigManager.normalizeAnimatedStyle(ConfigManager.IMG_STYLE_NOIR) == ConfigManager.IMG_STYLE_NOIR
       && ConfigManager.normalizeAnimatedStyle(ConfigManager.IMG_STYLE_DUOTONE) == ConfigManager.IMG_STYLE_DUOTONE
       && ConfigManager.normalizeAnimatedStyle(ConfigManager.IMG_STYLE_VIGNETTE) == ConfigManager.IMG_STYLE_VIGNETTE,
     "normalizeAnimatedStyle disables Blur/Pixel and preserves Original/Noir/Duotone/Cinema");

   java.io.File testRoot2 = new java.io.File(HostTests.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
   java.io.File tmpAnimDir = java.nio.file.Files.createTempDirectory(testRoot2.toPath(), "nb_anim_host").toFile();
   tmpAnimDir.deleteOnExit();
   android.content.Context animProviderCtx = new android.content.Context();
   animProviderCtx.setFilesDir(tmpAnimDir);
   boolean badAnimTraversal = false;
   try { NowBarConfigProvider.resolveSafeImageFile(animProviderCtx, android.net.Uri.parse("content://io.github.tavataan.nowbarcolor.provider/anim/..")); }
   catch (java.io.FileNotFoundException expected) { badAnimTraversal = true; }
   check(badAnimTraversal, "resolveSafeImageFile rejects /anim/.. traversal");
   java.io.File dummyAnim = CapsuleImageProcessor.getAnimatedImageFile(animProviderCtx, "global");
   dummyAnim.getParentFile().mkdirs();
   try (java.io.FileOutputStream fos = new java.io.FileOutputStream(dummyAnim)) { fos.write(new byte[]{71, 73, 70, 56}); }
   dummyAnim.deleteOnExit();
   check(dummyAnim.getCanonicalPath().equals(NowBarConfigProvider.resolveSafeImageFile(animProviderCtx, NowBarConfigProvider.buildAnimatedUri("global")).getCanonicalPath()),
     "resolveSafeImageFile resolves valid /anim/global inside capsule_images");

   android.graphics.drawable.AnimatedImageDrawable mockAnim = new android.graphics.drawable.AnimatedImageDrawable(320, 180);
   CapsuleImageDrawable animDr = new CapsuleImageDrawable();
   animDr.setBounds(0, 0, 320, 80);
   animDr.configureAnimated(null, mockAnim, 0xFF1E88E5, 40f, 35, ConfigManager.SCRIM_UNIFORM, false, 0f, 1.0f,
       1.5f, 0.5f, 0.5f, ConfigManager.IMG_STYLE_NOIR, ConfigManager.DUOTONE_MONET, 0xFF1E88E5, 0xFF9D4EDD, true, false);
   check(mockAnim.isRunning() && mockAnim.getCallback() == animDr,
     "CapsuleImageDrawable.configureAnimated starts animation and attaches Callback");
   android.graphics.Canvas testCanvas = new android.graphics.Canvas();
   animDr.draw(testCanvas);
   check(mockAnim.drawCalls == 1, "CapsuleImageDrawable.draw renders live AnimatedImageDrawable when active");
   animDr.setAnimationActive(false); // Simulate AOD / dozing / expand pause
   animDr.draw(testCanvas);
   check(!mockAnim.isRunning() && mockAnim.drawCalls == 1,
     "CapsuleImageDrawable pauses animation and falls back to frame_0 on AOD/expand");
   animDr.setAnimationActive(true);
   check(mockAnim.isRunning(), "CapsuleImageDrawable resumes animation cleanly on screen-on/collapse");

   // 8. Pure-Java GifFrameDecoder: synthetic GIF89a multi-frame (LZW, transparency, disposal 2, delay <20ms -> 100ms) + dimension bomb
   byte[] syntheticGif = new byte[]{
     'G','I','F','8','9','a',
     2, 0, 2, 0, (byte)0x80, 0, 0,
     (byte)0xFF, 0, 0,  0, 0, (byte)0xFF,
     0x21, (byte)0xF9, 4, 0x09, 1, 0, 0, 0,
     0x2C, 0, 0, 0, 0, 2, 0, 2, 0, 0,
     2, 3, 0x0C, (byte)0x92, 0x02, 0,
     0x21, (byte)0xF9, 4, 0x04, 8, 0, 0, 0,
     0x2C, 0, 0, 0, 0, 1, 0, 1, 0, 0,
     2, 2, 0x44, 0x01, 0,
     0x3B
   };
   final java.util.List<Integer> gifDelays = new java.util.ArrayList<>();
   final int[][] gifFrames = new int[2][];
   GifFrameDecoder.DecodeResult gifRes = GifFrameDecoder.decode(
       new java.io.ByteArrayInputStream(syntheticGif),
       new GifFrameDecoder.FrameConsumer() {
        @Override
        public boolean onFrame(int idx, int w, int h, int[] argb, int delayMs) {
         gifDelays.add(delayMs);
         gifFrames[idx] = argb.clone();
         return true;
        }
       }, null);
   check(gifRes.isSuccess() && gifRes.frameCount == 2 && gifRes.width == 2 && gifRes.height == 2,
     "GifFrameDecoder decodes synthetic multi-frame GIF89a");
   check(gifDelays.get(0) == 100 && gifDelays.get(1) == 80,
     "GifFrameDecoder normalizes delay <20ms to 100ms and preserves >=20ms");
   check(gifFrames[0][0] == 0xFF0000FF && gifFrames[0][1] == 0xFF000000 && gifFrames[0][2] == 0xFF0000FF,
     "GifFrameDecoder applies LZW and GCE transparency");
   check(gifFrames[1][0] == 0xFFFF0000 && gifFrames[1][2] == 0xFF000000,
     "GifFrameDecoder applies disposal=2 background restore before frame 1");

   byte[] dimBombGif = new byte[]{
     'G','I','F','8','9','a',
     (byte)0x88, 0x13, (byte)0x88, 0x13, 0, 0, 0, 0x3B // 5000x5000
   };
   GifFrameDecoder.DecodeResult bombRes = GifFrameDecoder.decode(
       new java.io.ByteArrayInputStream(dimBombGif),
       new GifFrameDecoder.FrameConsumer() {
        @Override public boolean onFrame(int i, int w, int h, int[] a, int d) { return true; }
       }, null);
   check(!bombRes.isSuccess() && bombRes.error != null,
     "GifFrameDecoder rejects 5000x5000 dimension bomb safely");

   // 9. AnimatedWebpMuxer: real RIFF chunk walk skipping EXIF + odd padding + 24-bit LE headers + FPS decimation
   byte[] syntheticSingleWebp = new byte[]{
     'R','I','F','F', 28, 0, 0, 0, 'W','E','B','P',
     'E','X','I','F', 3, 0, 0, 0, 1, 2, 3, 0, // odd 3-byte EXIF + 1 pad byte
     'V','P','8',' ', 5, 0, 0, 0, 10, 20, 30, 40, 50, 0 // odd 5-byte VP8 + pad
   };
   byte[] extractedVp8 = AnimatedWebpMuxer.extractVp8PayloadChunk(syntheticSingleWebp);
   check(extractedVp8 != null && extractedVp8.length == 13
       && extractedVp8[0] == 'V' && extractedVp8[1] == 'P' && extractedVp8[2] == '8' && extractedVp8[3] == ' ',
     "AnimatedWebpMuxer.extractVp8PayloadChunk skips preceding EXIF chunk and extracts VP8");

   AnimatedWebpMuxer muxer = new AnimatedWebpMuxer(480, 120, AnimatedWebpMuxer.MAX_OUTPUT_BYTES);
   check(muxer.addFrame(syntheticSingleWebp, 80) && muxer.addFrame(syntheticSingleWebp, 120),
     "AnimatedWebpMuxer accepts valid WebP frames");
   byte[] muxed = muxer.finish();
   check(muxed != null && muxed.length % 2 == 0
       && muxed[0] == 'R' && muxed[1] == 'I' && muxed[2] == 'F' && muxed[3] == 'F'
       && muxed[8] == 'W' && muxed[9] == 'E' && muxed[10] == 'B' && muxed[11] == 'P'
       && muxed[12] == 'V' && muxed[13] == 'P' && muxed[14] == '8' && muxed[15] == 'X'
       && (muxed[20] & 0x02) != 0,
     "AnimatedWebpMuxer emits valid RIFF/WEBP/VP8X header with animation flag");
   int vp8xWMinus1 = (muxed[24] & 0xFF) | ((muxed[25] & 0xFF) << 8) | ((muxed[26] & 0xFF) << 16);
   int vp8xHMinus1 = (muxed[27] & 0xFF) | ((muxed[28] & 0xFF) << 8) | ((muxed[29] & 0xFF) << 16);
   check(vp8xWMinus1 == 479 && vp8xHMinus1 == 119,
     "AnimatedWebpMuxer encodes 24-bit LE width-1 and height-1 in VP8X");
   check(muxed[30] == 'A' && muxed[31] == 'N' && muxed[32] == 'I' && muxed[33] == 'M'
       && muxed[42] == 0 && muxed[43] == 0,
     "AnimatedWebpMuxer emits ANIM chunk with loopCount=0 (infinite)");
   check(muxed[44] == 'A' && muxed[45] == 'N' && muxed[46] == 'M' && muxed[47] == 'F'
       && muxed[67] == 0x02,
     "AnimatedWebpMuxer emits ANMF chunk with flags=0x02");

   AnimatedWebpMuxer tinyCapMuxer = new AnimatedWebpMuxer(480, 120, 70);
   check(!tinyCapMuxer.addFrame(syntheticSingleWebp, 80),
     "AnimatedWebpMuxer aborts immediately when frame exceeds maxBytes");

   int[] fiftyFpsDelays = new int[150];
   java.util.Arrays.fill(fiftyFpsDelays, 20); // 50 fps, 3000ms total
   java.util.List<AnimatedWebpMuxer.DecimatedFrame> decimated = AnimatedWebpMuxer.decimateSchedule(fiftyFpsDelays);
   int decTotalMs = 0;
   boolean allGe67 = true;
   for (AnimatedWebpMuxer.DecimatedFrame df : decimated) {
    if (df.delayMs < AnimatedWebpMuxer.MIN_FRAME_DELAY_MS) allGe67 = false;
    decTotalMs += df.delayMs;
   }
   check(decimated.size() <= AnimatedWebpMuxer.MAX_OUTPUT_FRAMES
       && decTotalMs <= AnimatedWebpMuxer.MAX_OUTPUT_DURATION_MS
       && decTotalMs == 3000 && allGe67,
     "AnimatedWebpMuxer.decimateSchedule decimates 50fps to <=15fps preserving total duration");

   // 10. ConfigManager prebaked backward compat & CapsuleImageDrawable zero double-filter
   ConfigManager.Config legacyPrebaked = ConfigManager.Config.fromJsonString("{\\"colorMode\\":3,\\"imageAnimated\\":true,\\"imageStyle\\":1}");
   check(!legacyPrebaked.imageAnimPrebaked
       && legacyPrebaked.resolveImageStyleForCategory(ConfigManager.CAT_MEDIA) == ConfigManager.IMG_STYLE_ORIGINAL,
     "Legacy animated config defaults imageAnimPrebaked=false");
   legacyPrebaked.imageAnimPrebaked = true;
   legacyPrebaked.imageStyle = ConfigManager.IMG_STYLE_PIXEL;
   ConfigManager.Config rtPrebaked = ConfigManager.Config.fromJsonString(legacyPrebaked.toJsonString());
   check(rtPrebaked.imageAnimPrebaked
       && rtPrebaked.resolveImageStyleForCategory(ConfigManager.CAT_MEDIA) == ConfigManager.IMG_STYLE_PIXEL,
     "ConfigManager round-trips imageAnimPrebaked=true and preserves Pixel/Glass styles");

   android.graphics.drawable.AnimatedImageDrawable prebakedMockAnim = new android.graphics.drawable.AnimatedImageDrawable(480, 120);
   CapsuleImageDrawable prebakedDr = new CapsuleImageDrawable();
   prebakedDr.setBounds(0, 0, 480, 120);
   prebakedDr.configureAnimated(null, prebakedMockAnim, 0xFF1E88E5, 40f, 35, ConfigManager.SCRIM_UNIFORM, false, 0f, 1.0f,
       2.5f, 0.1f, 0.9f, ConfigManager.IMG_STYLE_NOIR, ConfigManager.DUOTONE_MONET, 0xFF1E88E5, 0xFF9D4EDD, true, true);
   check(prebakedMockAnim.getColorFilter() == null && prebakedMockAnim.isRunning(),
     "CapsuleImageDrawable applies zero ColorFilter when animPrebaked=true");

   // 11. Persistent Battery Capsule: Config, Policy, Throttling, Deduplication & HookMap v12
   ConfigManager.Config battCfg = new ConfigManager.Config();
   ConfigManager.CategoryConfig battCc = battCfg.categories.get(ConfigManager.CAT_BATTERY);
   check(battCc != null && !battCc.keepChargingCapsuleVisible,
     "CategoryConfig.keepChargingCapsuleVisible defaults to false");
   battCc.keepChargingCapsuleVisible = true;
   String battJson = battCfg.toJsonString();
   check(battJson.contains("\\"keepChargingCapsuleVisible\\":true"),
     "ConfigManager serializes keepChargingCapsuleVisible=true");

   check(BatteryCapsulePolicy.shouldKeepChargingCapsule(battCfg, true, false),
     "shouldKeepChargingCapsule returns true when enabled, plugged, not dismissed");
   check(!BatteryCapsulePolicy.shouldKeepChargingCapsule(battCfg, false, false),
     "shouldKeepChargingCapsule returns false when unplugged");
   check(!BatteryCapsulePolicy.shouldKeepChargingCapsule(battCfg, true, true),
     "shouldKeepChargingCapsule returns false after manual user dismissal");
   battCc.enabled = false;
   check(!BatteryCapsulePolicy.shouldKeepChargingCapsule(battCfg, true, false),
     "shouldKeepChargingCapsule returns false when battery category disabled");
   battCc.enabled = true;
   battCfg.masterEnabled = false;
   check(!BatteryCapsulePolicy.shouldKeepChargingCapsule(battCfg, true, false),
     "shouldKeepChargingCapsule returns false when masterEnabled=false");

   BatteryCapsulePolicy.VisualSnapshot snap1 = new BatteryCapsulePolicy.VisualSnapshot(true, 62, 2, 4, 1800000L);
   BatteryCapsulePolicy.VisualSnapshot snapTickSame = new BatteryCapsulePolicy.VisualSnapshot(true, 62, 2, 4, 1800000L);
   BatteryCapsulePolicy.VisualSnapshot snapLevelChanged = new BatteryCapsulePolicy.VisualSnapshot(true, 63, 2, 4, 1800000L);
   BatteryCapsulePolicy.VisualSnapshot snapSpeedChanged = new BatteryCapsulePolicy.VisualSnapshot(true, 62, 2, 1, 1800000L);
   check(snap1.hasVisibleChange(null)
       && !snapTickSame.hasVisibleChange(snap1)
       && snapLevelChanged.hasVisibleChange(snap1)
       && snapSpeedChanged.hasVisibleChange(snap1),
     "VisualSnapshot throttles identical visible state and triggers on level/speed changes");

   check("battery_plugged_in".equals(BatteryCapsulePolicy.primaryInfoFor(true))
       && "".equals(BatteryCapsulePolicy.primaryInfoFor(false)),
     "primaryInfoFor returns battery_plugged_in only on initial plug-in");

   java.util.List<String> stackKeys = new java.util.ArrayList<>(java.util.Arrays.asList(
     "media_key", BatteryCapsulePolicy.PERSISTENT_BATTERY_KEY, "timer_key", BatteryCapsulePolicy.PERSISTENT_BATTERY_KEY));
   java.util.List<Integer> dupIdx = new java.util.ArrayList<>();
   int firstBattIdx = BatteryCapsulePolicy.findPersistentIndexAndDuplicates(stackKeys, dupIdx);
   check(firstBattIdx == 1 && dupIdx.size() == 1 && dupIdx.get(0) == 3,
     "findPersistentIndexAndDuplicates locates primary entry and descending duplicate indices");

   check(HookMap.SCHEMA_VERSION == 14, "HookMap SCHEMA_VERSION bumped to 14");
   java.util.Map<String, String> battSlots = new java.util.LinkedHashMap<>();
   battSlots.put("itemManagerClass", "com.samsung.android.app.facewidget.domain.NowBarItemManager");
   battSlots.put("itemManagerRemovedMethod", "G");
   battSlots.put("itemManagerRemoveTopMethod", "L");
   battSlots.put("itemManagerForceUpdateMethod", "z");
   battSlots.put("itemManagerUpdateObserversMethod", "E");
   battSlots.put("itemManagerListField", "x");
   battSlots.put("itemManagerBatteryMgrField", "b");
   battSlots.put("batteryMgrRefreshMethod", "d");
   battSlots.put("batteryMgrDataField", "a");
   HookMap hmBatt = new HookMap(HookMap.SCHEMA_VERSION, "com.samsung.android.app.aodservice",
     893289000L, "8.9.32.89", 1L,
     "BaseCard", "bind", "blur", "color", "Stack", "refresh",
     null, null, null, null, null, null, null, null, null, null, null,
     "Media", null, null, null, null, null, null, null, null, null, null)
     .withBatterySlots(battSlots);
   HookMap hmBattRt = HookMap.fromJson(hmBatt.toJson());
   check(hmBattRt != null && hmBattRt.isBatteryPersistenceReady()
       && "d".equals(hmBattRt.batterySlot("batteryMgrRefreshMethod")),
     "HookMap v12 round-trips batterySlots and reports isBatteryPersistenceReady=true");
   java.util.Map<String, String> incompleteSlots = new java.util.LinkedHashMap<>(battSlots);
   incompleteSlots.remove("batteryMgrRefreshMethod");
   HookMap hmIncomplete = hmBatt.withBatterySlots(incompleteSlots);
   check(!hmIncomplete.isBatteryPersistenceReady(),
     "HookMap.isBatteryPersistenceReady degrades gracefully when a battery slot is missing");

   // 12. Expanding NowBarBatteryCardView from Blur mode clears SemBlurInfo & restores native background
   com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView battCard =
     new com.samsung.android.app.facewidget.presentation.NowBarBatteryCardView();
   Drawable nativeBattBg = new Drawable();
   battCard.B.setBackground(nativeBattBg);
   ConfigManager.Config blurCfg = new ConfigManager.Config();
   blurCfg.masterEnabled = true;
   blurCfg.styleMode = ConfigManager.STYLE_BLUR;
   blurCfg.globalColor = 0xFF1E88E5;
   hookField("sConfig").set(null, blurCfg);
   java.lang.reflect.Method applyOrRestore = NowBarHook.class.getDeclaredMethod("applyOrRestoreCardBackground", View.class);
   applyOrRestore.setAccessible(true);
   applyOrRestore.invoke(null, battCard);
   check(battCard.B.inspectBlur() != null && Boolean.TRUE.equals(InstanceTags.get(battCard, "nb_custom_applied")),
     "Collapsed NowBarBatteryCardView receives SemBlurInfo in Blur mode");
   battCard.expanded = true;
   applyOrRestore.invoke(null, battCard);
   check(battCard.B.inspectBlur() == null
       && !Boolean.TRUE.equals(InstanceTags.get(battCard, "nb_custom_applied")),
     "Expanded NowBarBatteryCardView clears SemBlurInfo and nb_custom_applied");
   battCard.expanded = false;
   battCard.B.setBackground(nativeBattBg);
   blurCfg.styleMode = ConfigManager.STYLE_SOLID;
   applyOrRestore.invoke(null, battCard);
   check(battCard.B.getBackground() != nativeBattBg && Boolean.TRUE.equals(InstanceTags.get(battCard, "nb_custom_applied")),
     "Collapsed NowBarBatteryCardView applies custom solid background");
   battCard.expanded = true;
   applyOrRestore.invoke(null, battCard);
   check(battCard.B.getBackground() == nativeBattBg
       && !Boolean.TRUE.equals(InstanceTags.get(battCard, "nb_custom_applied")),
     "Expanded NowBarBatteryCardView restores native background drawable");

   // 13. Deep contrast (depth > 5) for Flashlight & Now Brief + colored icon protection + category classification
   com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView torchCard =
     new com.samsung.android.app.facewidget.presentation.NowBarOngoingCardView();
   ViewGroup depthCur = torchCard.G;
   for (int d = 0; d < 7; d++) {
    ViewGroup next = new ViewGroup();
    depthCur.addView(next);
    depthCur = next;
   }
   android.widget.TextView torchDeepTv = new android.widget.TextView();
   torchDeepTv.setTextColor(0xFF000000);
   android.widget.ImageView torchDeepIcon = new android.widget.ImageView();
   ColorStateList origIconTint = ColorStateList.valueOf(0xFFFFC107);
   torchDeepIcon.setImageTintList(origIconTint);
   depthCur.addView(torchDeepTv);
   depthCur.addView(torchDeepIcon);

   Object torchItem = new Object() {
    public String getNotiID() { return "0|com.android.systemui|4660|Flashlight|1000"; }
    public String getNowBarPackage() { return "com.android.systemui"; }
    public String getNowBarKey() { return ""; }
    public String getPrimaryInfo() { return "Torch"; }
    public String getSecondaryInfo() { return ""; }
    public String getNowbarPrimaryInfo() { return ""; }
    public String getNowbarSecondaryInfo() { return ""; }
    public int getNowBarViewStyle() { return 0; }
   };
   InstanceTags.set(torchCard, "nb_cached_item", torchItem);
   java.lang.reflect.Method resolveCat = NowBarHook.class.getDeclaredMethod("resolveCategoryForCard", View.class);
   resolveCat.setAccessible(true);
   check(ConfigManager.CAT_FLASHLIGHT.equals(resolveCat.invoke(null, torchCard)),
     "Mixed-case SystemUI Flashlight notification resolves to CAT_FLASHLIGHT (not recorder)");

   Object other4660Item = new Object() {
    public String getNotiID() { return "0|com.example.otherapp|4660||1000"; }
    public String getNowBarPackage() { return "com.example.otherapp"; }
    public String getNowBarKey() { return ""; }
    public String getPrimaryInfo() { return ""; }
    public String getSecondaryInfo() { return ""; }
    public String getNowbarPrimaryInfo() { return ""; }
    public String getNowbarSecondaryInfo() { return ""; }
    public int getNowBarViewStyle() { return 0; }
   };
   InstanceTags.set(torchCard, "nb_cached_item", other4660Item);
   check(ConfigManager.CAT_OTHER_ONGOING.equals(resolveCat.invoke(null, torchCard)),
     "Numeric ID 4660 from non-SystemUI package does NOT false-match CAT_FLASHLIGHT");

   Object recorderItem = new Object() {
    public String getNotiID() { return "0|com.sec.android.app.voicenote|12|rec|1000"; }
    public String getNowBarPackage() { return "com.sec.android.app.voicenote"; }
    public String getNowBarKey() { return ""; }
    public String getPrimaryInfo() { return "Grabadora"; }
    public String getSecondaryInfo() { return ""; }
    public String getNowbarPrimaryInfo() { return ""; }
    public String getNowbarSecondaryInfo() { return ""; }
    public int getNowBarViewStyle() { return 0; }
   };
   InstanceTags.set(torchCard, "nb_cached_item", recorderItem);
   check(ConfigManager.CAT_RECORDER.equals(resolveCat.invoke(null, torchCard)),
     "Recycled NowBarOngoingCardView resolves CAT_RECORDER for voicenote");
   InstanceTags.set(torchCard, "nb_cached_item", torchItem);
   check(ConfigManager.CAT_FLASHLIGHT.equals(resolveCat.invoke(null, torchCard)),
     "Recycled NowBarOngoingCardView updates to CAT_FLASHLIGHT when item switches");

   ConfigManager.Config blackSolidCfg = new ConfigManager.Config();
   blackSolidCfg.masterEnabled = true;
   blackSolidCfg.styleMode = ConfigManager.STYLE_SOLID;
   blackSolidCfg.globalColor = 0xFF000000;
   blackSolidCfg.opacity = 100;
   hookField("sConfig").set(null, blackSolidCfg);
   torchCard.B.setBackground(new Drawable());
   applyOrRestore.invoke(null, torchCard);
   check(torchDeepTv.getTextColors().getDefaultColor() == 0xFFFFFFFF,
     "Flashlight deep TextView (depth > 5) forced to white over #000000 even when cardBg cleared");
   check(torchDeepIcon.getImageTintList() == origIconTint,
     "Colored ImageView icon at depth > 5 is NOT tinted/bleached by text contrast");

   // Simulate Now Brief GenUI View losing white text when Flashlight appears in stack, then recovering on refresh
   com.samsung.android.app.facewidget.presentation.NowBarBriefCardView briefCard =
     new com.samsung.android.app.facewidget.presentation.NowBarBriefCardView();
   ViewGroup briefDepth = briefCard.G;
   for (int d = 0; d < 7; d++) {
    ViewGroup next = new ViewGroup();
    briefDepth.addView(next);
    briefDepth = next;
   }
   android.widget.TextView briefDeepTv = new android.widget.TextView();
   briefDeepTv.setTextColor(0xFF000000);
   briefDepth.addView(briefDeepTv);
   applyOrRestore.invoke(null, briefCard);
   check(briefDeepTv.getTextColors().getDefaultColor() == 0xFFFFFFFF,
     "NowBarBriefCardView deep TextView restores white over dark module style");
   briefDeepTv.setTextColor(0xFF000000); // Simulate Samsung resetting Brief text to black when Torch appears
   applyOrRestore.invoke(null, briefCard);
   check(briefDeepTv.getTextColors().getDefaultColor() == 0xFFFFFFFF,
     "NowBarBriefCardView re-applies white text independently on stack/card refresh");
  } finally {
   l1Set.clear(); l2Set.clear(); pendingSet.clear(); handlesList.clear(); blurViews.clear(); mediaBackdropSet.clear();
   InstanceTags.clearAll();
   hookField("sLoadClassHooked").set(null, false);
   hookField("sSemBlurHookInstalled").set(null, false);
   hookField("sHotReloaded").set(null, false);
   hookField("sReceiverRegistered").set(null, false);
   hookField("sSysUiContext").set(null, null);
  }
 }
}'''
}


def run(args):
    subprocess.run([str(x) for x in args], check=True)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--android-jar', required=True)
    parser.add_argument('--source-root', type=Path, default=ROOT)
    args = parser.parse_args()
    jar = Path(args.android_jar).resolve()
    compile_only_jars = sorted((args.source_root / 'libs' / 'compile_only').glob('*.jar'))
    runtime_jars = sorted((args.source_root / 'libs' / 'runtime').glob('*.jar'))
    lib_jars = [str(j) for j in runtime_jars] + [str(j) for j in compile_only_jars]
    prod_cp = ':'.join([str(jar)] + lib_jars)
    javac = ['javac'] if shutil.which('javac') else ['java', 'com.sun.tools.javac.Main']
    with tempfile.TemporaryDirectory(prefix='nowbar-tests-') as temp:
        temp = Path(temp)
        production = temp / 'production'
        production.mkdir()
        run(javac + ['-encoding','UTF-8','-source','17','-target','17','-cp',prod_cp,'-d',production] + sorted((args.source_root/'src').rglob('*.java')))
        for getter in (True, False):
            source = temp / ('with-getter' if getter else 'without-getter')
            output = source / 'classes'
            output.mkdir(parents=True)
            for name, text in DOUBLES.items():
                if not getter and name == 'android/view/View.java':
                    text = text.replace('public SemBlurInfo semGetBlurInfo(){if(failGetter)throw new IllegalStateException();return blur;}', '')
                path = source / name
                path.parent.mkdir(parents=True, exist_ok=True)
                path.write_text(text)
            cp = ':'.join([str(production)] + lib_jars + [str(jar)])
            run(javac + ['-encoding','UTF-8','-source','17','-target','17','-cp',cp,'-d',output]+sorted(source.rglob('*.java')))
            run(['java','-cp',str(output)+':'+cp,'io.github.tavataan.nowbarcolor.HostTests',str(getter).lower()])
        # AOSP / incompatible ROM: optional Samsung blur API must fail harmlessly.
        view_file = source / 'android/view/View.java'
        text = view_file.read_text().replace('private SemBlurInfo blur;', '')
        text = text.replace('public void semSetBlurInfo(SemBlurInfo b){blurSets++;blur=b;if(b!=null)bg=blurBg;else if(bg==blurBg)bg=null;}', '')
        text = text.replace('public SemBlurInfo inspectBlur(){return blur;}', '')
        view_file.write_text(text)
        for path in output.glob('android/view/SemBlurInfo*.class'):
            path.unlink()
        smoke = source / 'io/github/tavataan/nowbarcolor/NoBlurTest.java'
        smoke.write_text("""package io.github.tavataan.nowbarcolor;
public class NoBlurTest {public static void main(String[] args){
android.view.View v=new android.view.View();
for(int i=0;i<100;i++)if(CapsuleStyle.blur(v,20,42))throw new AssertionError("unexpected blur support");
CapsuleStyle.gradient(v,1,2,20); Object gradient=v.getBackground();CapsuleStyle.clearBlur(v);
if(v.getBackground()!=gradient)throw new AssertionError("blur fallback erased gradient");
System.out.println("PASS missing Samsung blur API: 101 assertions");}}
""")
        run(javac + ['-source','17','-target','17','-cp',str(output)+':'+cp,'-d',output,view_file,smoke])
        run(['java','-cp',str(output)+':'+cp,'io.github.tavataan.nowbarcolor.NoBlurTest'])


if __name__ == '__main__':
    main()
