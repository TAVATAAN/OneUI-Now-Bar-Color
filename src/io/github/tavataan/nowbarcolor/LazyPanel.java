package io.github.tavataan.nowbarcolor;
import android.app.Application;
import android.os.*;
import android.util.Log;
import android.view.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import io.github.libxposed.api.XposedInterface;

final class LazyPanel {
 static final java.util.List<LazyPanel> active = new java.util.concurrent.CopyOnWriteArrayList<>();
 static final Set<ClassLoader> INSTALLED_LOADERS = Collections.synchronizedSet(new HashSet<>());
 static volatile String status = "NOT_INSTALLED";
 volatile boolean disposed;
 static void cleanup() {
  for (LazyPanel panel : active) {
   panel.disposed = true;
   panel.main.removeCallbacks(panel.settled);
  }
  active.clear();
  INSTALLED_LOADERS.clear();
 }

 final WeakHashMap<View,Boolean> pending=new WeakHashMap<>();
 final Handler main=new Handler(Looper.getMainLooper());
 final Runnable settled=this::settle;
 final Class<?> ongoing;
 final Method apply,item,expandedView;
 final Field expanded;
 final int expandStateArgIndex;
 View current;
 Object currentItem;
 boolean touch,refresh,flushing;
 long last;
 int skipped;
 LazyPanel(Class<?> card, HookMap map)throws Exception{
  this(card, map, 2);
 }
 LazyPanel(Class<?> card, HookMap map, int expandStateArgIndex)throws Exception{
  ongoing=card;apply=card.getDeclaredMethod(map.optimization("applyContent"));item=card.getMethod("getItem");
  Method ev = null;
  try { ev = card.getMethod("getExpandedView"); } catch (NoSuchMethodException ignored) {}
  expandedView = ev;
  expanded=card.getSuperclass().getDeclaredField(map.baseExpandField);expanded.setAccessible(true);
  this.expandStateArgIndex = expandStateArgIndex;
 }
 private static Method resolveMethod(Class<?> cls, String name, Class<?>[] primary, Class<?>[] fallback) throws NoSuchMethodException {
  try {
   return cls.getDeclaredMethod(name, primary);
  } catch (NoSuchMethodException e) {
   return cls.getDeclaredMethod(name, fallback);
  }
 }
 static void install(ClassLoader loader, HookMap map){
  java.util.List<XposedInterface.HookHandle> handles = new java.util.ArrayList<>();
  try{
   if(!Application.getProcessName().equals("com.android.systemui"))return;
   if(loader == null || !INSTALLED_LOADERS.add(loader)) return;
   Class<?> s=loader.loadClass(map.stackViewClass);
   Class<?> c=loader.loadClass(map.optimization("ongoingClass"));
   Class<?> b=c.getSuperclass(), i=c.getMethod("getItem").getReturnType();
   Method stackRefresh = resolveMethod(s, map.stackRefreshMethod,
    new Class<?>[]{CopyOnWriteArrayList.class},
    new Class<?>[]{i, CopyOnWriteArrayList.class});
   Method setExpandState;
   int expandArgIdx = 2;
   try {
    setExpandState = b.getDeclaredMethod(map.baseSetExpandStateMethod, i, boolean.class, boolean.class);
   } catch (NoSuchMethodException e) {
    setExpandState = b.getDeclaredMethod(map.baseSetExpandStateMethod, boolean.class, boolean.class, i);
    expandArgIdx = 0;
   }
   LazyPanel l=new LazyPanel(c, map, expandArgIdx);
   Method[] ms={s.getDeclaredMethod(map.optimization("touchStart"),MotionEvent.class),stackRefresh,l.apply,
    i.getMethod("getOngoingExpandView"),s.getDeclaredMethod(map.optimization("cardClick"),s,View.class),b.getDeclaredMethod(map.baseExpandMethod,boolean.class),
    setExpandState,c.getMethod("onAttachedToWindow")};
   for(int n=0;n<ms.length;n++){final int id=n;
    XposedInterface.HookHandle handle = NowBarHook.hookOptimizationExecutable(ms[n], chain -> l.run(id, chain));
    if(handle == null) throw new IllegalStateException("Hook installation failed on " + ms[n].getName());
    handles.add(handle);
   }
   active.add(l); status = "ACTIVE";
   Log.i("LazyPanelTrial","installed");
  }catch(Exception e){
   if(loader != null) INSTALLED_LOADERS.remove(loader);
   for (XposedInterface.HookHandle handle : handles) NowBarHook.removeOptimizationHook(handle);
   status = "SKIPPED: " + e.getClass().getSimpleName() + ": " + e.getMessage();
   Log.e("LazyPanelTrial","install",e);
  }
 }
 Object run(int id,XposedInterface.Chain c)throws Throwable{
  if(disposed || Looper.myLooper()!=Looper.getMainLooper())return c.proceed();
  Object self=c.getThisObject();
  if(id==0){boolean old=touch;touch=true;last=SystemClock.uptimeMillis();try{return c.proceed();}finally{touch=old;}}
  if(id==1){boolean old=refresh;refresh=touch;try{return c.proceed();}finally{refresh=old;}}
  if(id==2){
   View v=(View)self;
   if(flushing || !refresh || expanded.getBoolean(v)){pending.remove(v);return c.proceed();}
   View prev=current;Object prevItem=currentItem;current=v;currentItem=item.invoke(v);
   try{return c.proceed();}finally{current=prev;currentItem=prevItem;}
  }
  if(id==3){
   Object panel=c.proceed();
   if(panel!=null && current!=null && self==currentItem && !flushing){
    pending.put(current,true);skipped++;
    main.removeCallbacks(settled);main.postDelayed(settled,220);
    return null;
   }
   return panel;
  }
  if(id==4){flush((View)c.getArgs().get(1),"click");}
  else if(id==5 && Boolean.TRUE.equals(c.getArgs().get(0)))flush((View)self,"expand");
  else if(id==6 && c.getArgs().size() > expandStateArgIndex && Boolean.TRUE.equals(c.getArgs().get(expandStateArgIndex)))flush((View)self,"state");
  else if(id==7 && SystemClock.uptimeMillis()-last>=220)flush((View)self,"attach");
  return c.proceed();
 }
 void flush(View v,String why){
  if(disposed || v==null || flushing || !pending.containsKey(v))return;
  flushing=true;
  try{apply.invoke(v); pending.remove(v);
   String viewState = expandedView != null ? String.valueOf(expandedView.invoke(v) != null) : "n/a";
   Log.i("LazyPanelTrial","built "+why+" view="+viewState);}
  catch(Exception e){Log.e("LazyPanelTrial","build",e);}
  finally{flushing=false;}
 }
 void settle(){
  if(disposed) return;
  if(SystemClock.uptimeMillis()-last<220){main.postDelayed(settled,220);return;}
  for(View v:new ArrayList<>(pending.keySet()))if(v!=null && v.isAttachedToWindow())flush(v,"idle");
  Log.i("LazyPanelTrial","deferred "+skipped);skipped=0;
 }
}
