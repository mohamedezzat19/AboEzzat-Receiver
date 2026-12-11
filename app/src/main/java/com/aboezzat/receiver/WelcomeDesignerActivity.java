package com.aboezzat.receiver;

import android.app.*;
import android.content.*;
import android.content.ActivityNotFoundException;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.util.TypedValue;
import android.widget.*;

/** TV-first direct editor: DPAD selects the visible home-screen element, OK edits it. */
public class WelcomeDesignerActivity extends Activity {
 private static final int PICK_BG=4101,PICK_LARGE=4102,PICK_SMALL=4103;
 private static final int BG=0,SMALL=1,BRAND=2,SUBTITLE=3,STATUS=4,HINT=5,LARGE=6,GREETING=7,DHIKR=8;
 private final View[] targets=new View[9]; private int selected=BG;
 private FrameLayout root,art; private ImageView bg,large,small; private View greetingFrame,largeFrameOrnament,smallFrameOrnament;
 private TextView brand,subtitle,status,hint,greeting,dhikr; private View wifiIcon,tvIcon,greetingOrnament,dhikrOrnament;
 private SharedPreferences design,receiver;
 private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}

 @Override public void onCreate(Bundle state){
  super.onCreate(state);design=getSharedPreferences("welcome_designer",0);receiver=getSharedPreferences("receiver_settings",0);
  getWindow().setStatusBarColor(Color.rgb(3,12,32));getWindow().setNavigationBarColor(Color.rgb(3,12,32));
  root=new FrameLayout(this);root.setBackgroundColor(Color.rgb(3,12,32));
  art=new FrameLayout(this);art.setFocusable(true);art.setFocusableInTouchMode(true);
  bg=new ImageView(this);bg.setScaleType(ImageView.ScaleType.FIT_CENTER);bg.setAdjustViewBounds(true);
  String bundled=design.getString("background_asset","");String uri=design.getString("background","");
  if(!bundled.isEmpty()&&!loadBundledBackground(bundled))bg.setImageResource(R.drawable.welcome_background);
  else if(bundled.isEmpty()&&uri.isEmpty())bg.setImageResource(R.drawable.welcome_background);
  else if(bundled.isEmpty())try{bg.setImageURI(Uri.parse(uri));}catch(Exception e){bg.setImageResource(R.drawable.welcome_background);}
  art.addView(bg,new FrameLayout.LayoutParams(-1,-1));root.addView(art,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
  buildTargets();setContentView(root);
  root.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->syncArtworkBounds());
  root.post(()->{syncArtworkBounds();select(BG);});
  art.setOnClickListener(v->{select(BG);editSelected();});
  art.setOnKeyListener((v,key,event)->handleKey(event));
 }

 private String[] bundledBackgrounds(){
  try{String[] files=getAssets().list("welcome_backgrounds");java.util.ArrayList<String> valid=new java.util.ArrayList<>();
   if(files!=null)for(String file:files){String lower=file.toLowerCase(java.util.Locale.ROOT);
    if(lower.endsWith(".png")||lower.endsWith(".jpg")||lower.endsWith(".jpeg")||lower.endsWith(".webp"))valid.add(file);}
   java.util.Collections.sort(valid,String.CASE_INSENSITIVE_ORDER);return valid.toArray(new String[0]);
  }catch(Exception e){return new String[0];}
 }
 private boolean loadBundledBackground(String file){
  try(java.io.InputStream in=getAssets().open("welcome_backgrounds/"+file)){
   Bitmap bitmap=BitmapFactory.decodeStream(in);if(bitmap==null)return false;
   bg.setImageDrawable(new BitmapDrawable(getResources(),bitmap));return true;
  }catch(Exception e){return false;}
 }
 private void chooseBackgroundSource(){
  Toast.makeText(this,"جاري تحميل قائمة خلفيات GitHub...",Toast.LENGTH_SHORT).show();
  new Thread(()->{
   java.util.ArrayList<String> names=new java.util.ArrayList<>();
   java.util.ArrayList<String> urls=new java.util.ArrayList<>();
   try{
    java.net.HttpURLConnection connection=(java.net.HttpURLConnection)new java.net.URL(
     "https://api.github.com/repos/mohamedezzat19/AboEzzat-Receiver/contents/app/src/main/assets/welcome_backgrounds").openConnection();
    connection.setConnectTimeout(8000);connection.setReadTimeout(10000);connection.setRequestProperty("User-Agent","AboEzzat-Receiver");
    try(java.io.InputStream in=connection.getInputStream();java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){
     byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);
     org.json.JSONArray array=new org.json.JSONArray(new String(out.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
     for(int i=0;i<array.length();i++){
      org.json.JSONObject item=array.getJSONObject(i);String name=item.optString("name","");
      String lower=name.toLowerCase(java.util.Locale.ROOT);
      if(lower.endsWith(".png")||lower.endsWith(".jpg")||lower.endsWith(".jpeg")||lower.endsWith(".webp")){
       names.add(name);urls.add(item.optString("download_url",""));
      }
     }
    }finally{connection.disconnect();}
   }catch(Exception ignored){}
   runOnUiThread(()->showBackgroundChoices(names,urls));
  }).start();
 }
 private void showBackgroundChoices(java.util.ArrayList<String> remoteNames,java.util.ArrayList<String> remoteUrls){
  String[] local=bundledBackgrounds();
  java.util.ArrayList<String> labels=new java.util.ArrayList<>();
  labels.add("الخلفية الأصلية");
  for(String name:remoteNames)labels.add("من GitHub: "+name);
  for(String name:local)labels.add("داخل التطبيق: "+name);
  labels.add("اختيار صورة من المعرض");
  new AlertDialog.Builder(this).setTitle("اختيار خلفية الشاشة").setItems(labels.toArray(new String[0]),(dialog,which)->{
   if(which==0){design.edit().remove("background_asset").remove("background").apply();bg.setImageResource(R.drawable.welcome_background);syncArtworkBounds();return;}
   if(which==labels.size()-1){pick(PICK_BG);return;}
   if(which<=remoteNames.size()){downloadRemoteBackground(remoteNames.get(which-1),remoteUrls.get(which-1));return;}
   String file=local[which-1-remoteNames.size()];
   if(loadBundledBackground(file)){design.edit().putString("background_asset",file).remove("background").apply();syncArtworkBounds();}
   else Toast.makeText(this,"تعذر فتح الخلفية "+file,Toast.LENGTH_LONG).show();
  }).show();
 }
 private void downloadRemoteBackground(String name,String url){
  if(url==null||url.isEmpty()){Toast.makeText(this,"رابط الخلفية غير متاح",Toast.LENGTH_LONG).show();return;}
  Toast.makeText(this,"جاري تنزيل الخلفية...",Toast.LENGTH_SHORT).show();
  new Thread(()->{
   java.io.File target=new java.io.File(getFilesDir(),"welcome_background_"+name.replaceAll("[^A-Za-z0-9._-]","_"));
   java.io.File temp=new java.io.File(target.getAbsolutePath()+".tmp");boolean ok=false;
   try{
    java.net.HttpURLConnection connection=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
    connection.setConnectTimeout(10000);connection.setReadTimeout(20000);connection.setRequestProperty("User-Agent","AboEzzat-Receiver");
    try(java.io.InputStream in=connection.getInputStream();java.io.OutputStream out=new java.io.FileOutputStream(temp)){
     byte[] buffer=new byte[16384];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);out.flush();ok=temp.length()>0;
    }finally{connection.disconnect();}
    if(ok){if(target.exists())target.delete();ok=temp.renameTo(target);}
   }catch(Exception ignored){temp.delete();}
   final boolean success=ok;
   runOnUiThread(()->{
    if(!success){Toast.makeText(this,"تعذر تنزيل الخلفية من GitHub",Toast.LENGTH_LONG).show();return;}
    Uri saved=Uri.fromFile(target);design.edit().putString("background",saved.toString()).remove("background_asset").apply();
    bg.setImageURI(saved);syncArtworkBounds();Toast.makeText(this,"تم حفظ الخلفية واختيارها",Toast.LENGTH_SHORT).show();
   });
  }).start();
 }
 private void syncArtworkBounds(){
  if(root==null||art==null||bg==null||root.getWidth()<=0)return;
  android.graphics.drawable.Drawable drawable=bg.getDrawable();
  int iw=drawable==null?16:drawable.getIntrinsicWidth(),ih=drawable==null?9:drawable.getIntrinsicHeight();
  if(iw<=0||ih<=0){iw=16;ih=9;}
  int height=Math.max(1,Math.round(root.getWidth()*(ih/(float)iw)));
  ViewGroup.LayoutParams params=art.getLayoutParams();
  if(params!=null&&params.height!=height){params.height=height;art.setLayoutParams(params);}
  art.post(this::layoutTargets);
 }
 private static class OrnamentView extends View {
  private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final boolean circular;
  OrnamentView(Activity c){this(c,false);}
  OrnamentView(Activity c,boolean circle){super(c);circular=circle;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
  private void leaf(Canvas c,float x,float y,float angle,float sx,float sy){
   c.save();c.translate(x,y);c.rotate(angle);p.setStyle(Paint.Style.FILL);p.setColor(0xffc58b32);
   c.drawOval(-sx,-sy,sx,sy,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1f,getResources().getDisplayMetrics().density*.65f));p.setColor(0xffffe7a0);
   c.drawLine(0,-sy*.72f,0,sy*.72f,p);c.restore();
  }
  private void flower(Canvas c,float x,float y,float scale){\n   c.save();c.translate(x,y);for(int i=0;i<8;i++){c.save();c.rotate(i*45);p.setStyle(Paint.Style.FILL);p.setColor((i%2==0)?0xffd7a348:0xfff0ca70);c.drawOval(-2.2f*scale,-8f*scale,2.2f*scale,-2.5f*scale,p);c.restore();}p.setColor(0xffffe7a0);c.drawCircle(0,0,2.3f*scale,p);c.restore();\n  }\n  private void curl(Canvas c,float x,float y,float sx,float sy){
   c.save();c.translate(x,y);c.scale(sx,sy);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.2f,getResources().getDisplayMetrics().density*1.3f));p.setStrokeCap(Paint.Cap.ROUND);p.setColor(0xffffd978);
   Path q=new Path();q.moveTo(0,18);q.cubicTo(1,7,10,1,22,0);q.cubicTo(15,1,13,11,6,12);q.cubicTo(1,12,1,6,7,6);c.drawPath(q,p);
   leaf(c,11,5,38,2.2f,5f);leaf(c,7,13,-42,2.2f,5f);
   p.setStyle(Paint.Style.FILL);p.setColor(0xffe2b14e);c.drawCircle(22,0,3.2f,p);c.restore();
  }
  @Override protected void onDraw(Canvas c){
   super.onDraw(c);float w=getWidth(),h=getHeight();if(w<2||h<2)return;
   float inset=Math.max(4f,getResources().getDisplayMetrics().density*5f);
   if(circular){float cx=w/2f,cy=h/2f,r=Math.min(w,h)/2f-inset;float scale=Math.max(.8f,Math.min(w,h)/120f);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.5f,getResources().getDisplayMetrics().density*2f));p.setColor(0xffc58b32);c.drawCircle(cx,cy,r,p);p.setStrokeWidth(Math.max(1f,getResources().getDisplayMetrics().density*.8f));p.setColor(0xffffe7a0);c.drawCircle(cx,cy,r-3,p);
    for(int i=0;i<56;i++){double a=Math.PI*2*i/56;float x=cx+(float)Math.cos(a)*(r-5),y=cy+(float)Math.sin(a)*(r-5);float angle=(float)Math.toDegrees(a)+90;leaf(c,x,y,angle-40,2f*scale,5f*scale);leaf(c,x,y,angle+40,1.7f*scale,4.5f*scale);}
    for(int i=0;i<8;i++){double a=Math.PI*2*i/8;float x=cx+(float)Math.cos(a)*(r-1),y=cy+(float)Math.sin(a)*(r-1);flower(c,x,y,scale*.85f);}
    return;}
   RectF r=new RectF(inset,inset,w-inset,h-inset);
   p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(1.5f,getResources().getDisplayMetrics().density*2f));p.setColor(0xffc58b32);c.drawRoundRect(r,8,8,p);
   p.setStrokeWidth(Math.max(1f,getResources().getDisplayMetrics().density*.8f));p.setColor(0xffffe7a0);c.drawRoundRect(new RectF(r.left+3,r.top+3,r.right-3,r.bottom-3),6,6,p);
   float scale=Math.max(.8f,Math.min(w,h)/100f);float step=Math.max(18f,getResources().getDisplayMetrics().density*22f);
   for(float x=r.left+step;x<r.right-step*.5f;x+=step){leaf(c,x,r.top+4,90,2.1f*scale,5f*scale);leaf(c,x,r.top+4,-90,2.1f*scale,5f*scale);leaf(c,x,r.bottom-4,90,2.1f*scale,5f*scale);leaf(c,x,r.bottom-4,-90,2.1f*scale,5f*scale);}
   curl(c,r.left+3,r.top+3,1,1);curl(c,r.right-3,r.top+3,-1,1);curl(c,r.left+3,r.bottom-3,1,-1);curl(c,r.right-3,r.bottom-3,-1,-1);
  }
 }
 private static class SymbolView extends View {
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG); private final boolean wifi;
  SymbolView(Activity c,boolean isWifi){super(c);wifi=isWifi;setLayerType(View.LAYER_TYPE_SOFTWARE,null);}
  @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight();paint.setColor(0xffffd071);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(2,w*.045f));paint.setStrokeCap(Paint.Cap.ROUND);
   if(wifi){float cx=w/2f,cy=h*.78f,r=w*.40f;for(int n=3;n>=1;n--){float rr=r*n/3f;RectF oval=new RectF(cx-rr,cy-rr,cx+rr,cy+rr);c.drawArc(oval,225,90,false,paint);}paint.setStyle(Paint.Style.FILL);c.drawCircle(cx,cy,w*.055f,paint);}
   else{RectF frame=new RectF(w*.08f,h*.12f,w*.92f,h*.78f);c.drawRoundRect(frame,w*.09f,h*.09f,paint);c.drawLine(w*.5f,h*.79f,w*.5f,h*.91f,paint);c.drawLine(w*.32f,h*.92f,w*.68f,h*.92f,paint);}
  }
 }
 private void buildTargets(){
  large=image(true);small=image(false); largeFrameOrnament=new OrnamentView(this,true); art.addView(largeFrameOrnament); smallFrameOrnament=new OrnamentView(this,true); art.addView(smallFrameOrnament);
  brand=makeText(design.getString("brand_text","Abo Ezzat"),0xfff7c452,true);
  subtitle=makeText(design.getString("brand_subtitle","R E C E I V E R"),0xffe8ecf5,false);
  status=makeText(design.getString("status_heading","جهاز الاستقبال جاهز"),Color.WHITE,true);
  hint=makeText(design.getString("status_hint","في انتظار الرابط من جهازك"),0xffe6ebf5,false);
  greeting=makeText(receiver.getString("welcome_greeting_override","أهلاً بك يا أبو عزت"),0xfff4c65b,true);
  greetingFrame=new View(this); GradientDrawable welcomeFrame=new GradientDrawable(); welcomeFrame.setColor(0x120b2c55); welcomeFrame.setCornerRadius(dp(12)); welcomeFrame.setStroke(dp(3),0xffffd071); greetingFrame.setBackground(welcomeFrame); art.addView(greetingFrame);
  dhikr=makeText(design.getString("remembrance_text","سبحان الله وبحمده سبحان الله العظيم"),0xffffebbe,true);
  wifiIcon=new SymbolView(this,true); art.addView(wifiIcon); tvIcon=new SymbolView(this,false); art.addView(tvIcon); greetingOrnament=new OrnamentView(this); art.addView(greetingOrnament); dhikrOrnament=new OrnamentView(this); art.addView(dhikrOrnament);
  targets[BG]=art;targets[SMALL]=small;targets[BRAND]=brand;targets[SUBTITLE]=subtitle;targets[STATUS]=status;targets[HINT]=hint;targets[LARGE]=large;targets[GREETING]=greeting;targets[DHIKR]=dhikr;
  for(int i=1;i<targets.length;i++){final int index=i;View v=targets[i];v.setFocusable(true);v.setFocusableInTouchMode(true);v.setOnClickListener(w->{select(index);editSelected();});
   if(index==SMALL||index==LARGE)v.setOnLongClickListener(w->{select(index);removeSelectedImage();return true;});
   v.setOnKeyListener((w,k,e)->handleKey(e));}
  loadPhoto(large,true);loadPhoto(small,false);
 }
 private ImageView image(boolean isLarge){
  ImageView v=new ImageView(this);v.setScaleType(ImageView.ScaleType.CENTER_CROP);
  GradientDrawable shape=new GradientDrawable();shape.setShape(GradientDrawable.OVAL);shape.setColor(0x100b2c55);shape.setStroke(dp(isLarge?5:2),0xffffd071);
  v.setBackground(shape);v.setClipToOutline(true);art.addView(v);return v;
 }
 private TextView makeText(String value,int color,boolean bold){
  TextView v=new TextView(this);v.setText(value);v.setTextColor(color);v.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
  v.setGravity(Gravity.CENTER);v.setIncludeFontPadding(false);v.setShadowLayer(dp(2),0,dp(1),0x96000000);v.setTextDirection(View.TEXT_DIRECTION_LOCALE);if(value.isEmpty())v.setVisibility(View.GONE);art.addView(v);return v;
 }
 private boolean handleKey(KeyEvent e){
  if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;int k=e.getKeyCode();
  if(k==KeyEvent.KEYCODE_DPAD_RIGHT||k==KeyEvent.KEYCODE_DPAD_DOWN||k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_UP){moveSelection(k);return true;}
  if(k==KeyEvent.KEYCODE_DPAD_CENTER||k==KeyEvent.KEYCODE_ENTER||k==KeyEvent.KEYCODE_NUMPAD_ENTER){editSelected();return true;}
  if(k==KeyEvent.KEYCODE_DEL||k==KeyEvent.KEYCODE_FORWARD_DEL){if(selected==SMALL||selected==LARGE){removeSelectedImage();return true;}}
  if(k==KeyEvent.KEYCODE_BACK){finish();return true;}return false;
 }
 private void layoutTargets(){
  if(art==null||art.getWidth()==0||art.getHeight()==0)return;
  float portraitHeight=.320f*art.getWidth()/Math.max(1f,art.getHeight());
  place(large,.340f,.075f,.320f,portraitHeight,.034f);
  place(largeFrameOrnament,.323f,.058f,.354f,portraitHeight+.034f,0f);
  place(small,.043f,.066f,.069f,.108f,.020f);
  place(smallFrameOrnament,.032f,.052f,.091f,.136f,0f);
  place(brand,.145f,.108f,.225f,.078f,.036f);
  place(subtitle,.166f,.169f,.145f,.035f,.017f);
  place(tvIcon,.092f,.106f,.050f,.070f,.014f);
  place(wifiIcon,.910f,.120f,.075f,.110f,0f);
  place(status,.735f,.112f,.275f,.075f,.026f);
  place(hint,.700f,.174f,.310f,.090f,.022f);
  fitSingleLine(status,art.getWidth()*.260f);
  fitSingleLine(hint,art.getWidth()*.300f);
  fitSingleLine(brand,art.getWidth()*.190f);
  fitSingleLine(subtitle,art.getWidth()*.165f);
  float greetingW=contentWidth(greeting,.82f,.30f);
  float dhikrW=contentWidth(dhikr,.90f,.38f);
  place(greetingOrnament,.5f-greetingW*.55f,.680f,greetingW*1.10f,.145f,0f);
  place(greetingFrame,.5f-greetingW*.50f,.696f,greetingW,.112f,0f);
  place(greeting,.5f-greetingW*.47f,.690f,greetingW*.94f,.112f,.043f);
  place(dhikrOrnament,.5f-dhikrW*.55f,.864f,dhikrW*1.10f,.105f,0f);
  place(dhikr,.5f-dhikrW*.50f,.872f,dhikrW,.075f,.029f);
  largeFrameOrnament.bringToFront(); smallFrameOrnament.bringToFront();
  greetingOrnament.bringToFront(); dhikrOrnament.bringToFront();
  small.bringToFront(); tvIcon.bringToFront();
  largeFrameOrnament.bringToFront(); smallFrameOrnament.bringToFront();
  greetingFrame.bringToFront(); greeting.bringToFront();
  for(int i=1;i<targets.length;i++)if(targets[i]!=null)targets[i].bringToFront();
  largeFrameOrnament.bringToFront(); smallFrameOrnament.bringToFront();
  greetingOrnament.bringToFront(); dhikrOrnament.bringToFront();
 }
 private float contentWidth(TextView v,float maxFraction,float minFraction){
  String value=v.getText()==null?"":v.getText().toString();
  float textSize=v.getTextSize();
  float measured=v.getPaint().measureText(value)+dp(44);
  return Math.max(art.getWidth()*minFraction,Math.min(art.getWidth()*maxFraction,measured));
 }
 private void fitSingleLine(TextView v,float maxWidth){
  if(v==null)return;
  v.setSingleLine(true);v.setMaxLines(1);v.setEllipsize(null);
  float size=v.getTextSize();float measured=v.getPaint().measureText(v.getText().toString());
  if(measured>maxWidth&&measured>0)v.setTextSize(TypedValue.COMPLEX_UNIT_PX,Math.max(dp(11),size*maxWidth/measured));
 }
 private void place(View v,float x,float y,float w,float h,float font){
  FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(1,Math.round(art.getWidth()*w)),Math.max(1,Math.round(art.getHeight()*h)));
  p.gravity=Gravity.TOP|Gravity.LEFT;v.setLayoutParams(p);v.setX(art.getWidth()*x);v.setY(art.getHeight()*y);
  if(v instanceof TextView){((TextView)v).setTextSize(0,Math.max(dp(10),art.getWidth()*font));TextView tv=(TextView)v;if(v==status||v==hint){tv.setSingleLine(true);tv.setMaxLines(1);tv.setEllipsize(null);}else{tv.setSingleLine(true);tv.setEllipsize(android.text.TextUtils.TruncateAt.END);}}
 }
 private void moveSelection(int keyCode){
  if(art==null)return;
  View current=targets[selected];float cx=current==art?art.getWidth()/2f:current.getX()+current.getWidth()/2f;
  float cy=current==art?art.getHeight()/2f:current.getY()+current.getHeight()/2f;
  int best=-1;double bestScore=Double.MAX_VALUE;
  for(int i=0;i<targets.length;i++){
   View candidate=targets[i];if(i==selected||candidate.getVisibility()!=View.VISIBLE)continue;
   float dx=candidate.getX()+candidate.getWidth()/2f-cx;
   float dy=candidate.getY()+candidate.getHeight()/2f-cy;
   float primary,cross;
   if(keyCode==KeyEvent.KEYCODE_DPAD_RIGHT){if(dx<=dp(4))continue;primary=dx;cross=Math.abs(dy);}
   else if(keyCode==KeyEvent.KEYCODE_DPAD_LEFT){if(dx>=-dp(4))continue;primary=-dx;cross=Math.abs(dy);}
   else if(keyCode==KeyEvent.KEYCODE_DPAD_DOWN){if(dy<=dp(4))continue;primary=dy;cross=Math.abs(dx);}
   else {if(dy>=-dp(4))continue;primary=-dy;cross=Math.abs(dx);}
   double score=primary+cross*1.65;
   if(score<bestScore){bestScore=score;best=i;}
  }
  if(best>=0)select(best);
 }
 private void select(int index){
  if(index!=BG&&targets[index].getVisibility()!=View.VISIBLE)return;
  selected=index;
  for(int i=1;i<targets.length;i++){
   View v=targets[i];boolean active=i==selected;GradientDrawable glow=new GradientDrawable();
   glow.setShape((i==SMALL||i==LARGE)?GradientDrawable.OVAL:GradientDrawable.RECTANGLE);
   glow.setColor(active?0x303fcfff:Color.TRANSPARENT);
   glow.setStroke(active?dp(4):0,active?0xffffd34f:Color.TRANSPARENT);glow.setCornerRadius(dp(8));
   v.setForeground(glow);v.setElevation(active?dp(16):0);v.setScaleX(active?1.035f:1f);v.setScaleY(active?1.035f:1f);
  }
  GradientDrawable edge=new GradientDrawable();edge.setColor(Color.TRANSPARENT);edge.setStroke(selected==BG?dp(3):0,0xffffd34f);art.setForeground(edge);
  targets[selected].requestFocus();
 }
 private void editSelected(){if(selected==BG)chooseBackgroundSource();else if(selected==LARGE)pick(PICK_LARGE);else if(selected==SMALL)pick(PICK_SMALL);else editText(selected);}
 private void editText(int index){
  final String key,initial;final SharedPreferences store;
  switch(index){
   case BRAND:key="brand_text";initial="Abo Ezzat";store=design;break;
   case SUBTITLE:key="brand_subtitle";initial="R E C E I V E R";store=design;break;
   case STATUS:key="status_heading";initial="جهاز الاستقبال جاهز";store=design;break;
   case HINT:key="status_hint";initial="في انتظار الرابط من جهازك";store=design;break;
   case GREETING:key="welcome_greeting_override";initial="أهلاً بك يا أبو عزت";store=receiver;break;
   default:key="remembrance_text";initial="سبحان الله وبحمده سبحان الله العظيم";store=design;
  }
  EditText input=new EditText(this);input.setText(store.getString(key,initial));input.setTextColor(Color.WHITE);input.setTextSize(18);
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle("تعديل الكتابة").setView(input)
   .setPositiveButton("حفظ",(d,w)->{String value=input.getText().toString().trim();store.edit().putString(key,value).apply();((TextView)targets[index]).setText(value);targets[index].setVisibility(View.VISIBLE);layoutTargets();select(index);})
   .setNeutralButton("حذف",(d,w)->{store.edit().putString(key,"").apply();((TextView)targets[index]).setText("");targets[index].setVisibility(View.GONE);})
   .setNegativeButton("إلغاء",null).create();
  dialog.show();
 }
 private void removeSelectedImage(){
  boolean isLarge=selected==LARGE;String prefix=isLarge?"welcome_portrait_":"brand_portrait_";
  new AlertDialog.Builder(this).setMessage("حذف الصورة من شاشة الترحيب؟")
   .setPositiveButton("حذف",(d,w)->{SharedPreferences.Editor edit=receiver.edit().remove(prefix+"uri").remove(prefix+"rotation").remove(prefix+"zoom").remove(prefix+"pan_x").remove(prefix+"pan_y");
   if(!isLarge)edit.putBoolean("brand_portrait_hidden",true);edit.apply();(isLarge?large:small).setImageDrawable(null);(isLarge?large:small).setVisibility(View.VISIBLE);})
   .setNegativeButton("إلغاء",null).show();
 }
 private void pick(int request){
  // Fire TV builds often do not include DocumentsUI. Try available image pickers.
  Intent[] choices = new Intent[] {
   new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),
   new Intent(Intent.ACTION_PICK, android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI).setType("image/*"),
   new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
  };
  for(Intent intent:choices){
   intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
   try{startActivityForResult(intent,request);return;}catch(ActivityNotFoundException ignored){}catch(Exception ignored){}
  }
  Toast.makeText(this,"مفيش تطبيق صور متاح على الجهاز. افتح مدير الملفات أو ثبّت معرض صور.",Toast.LENGTH_LONG).show();
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
  Uri uri=savePickedImage(data.getData());if(uri==null){Toast.makeText(this,"تعذر قراءة الصورة المختارة",Toast.LENGTH_LONG).show();return;}
  if(request==PICK_BG){
   Uri permanent=copyBackgroundToPrivateStorage(data.getData());
   if(permanent==null){Toast.makeText(this,"تعذر حفظ الخلفية داخل التطبيق",Toast.LENGTH_LONG).show();return;}
   design.edit().putString("background",permanent.toString()).remove("background_asset").apply();
   bg.setImageURI(permanent);syncArtworkBounds();
  }
  else if(request==PICK_LARGE||request==PICK_SMALL){
   boolean isLarge=request==PICK_LARGE;String prefix=isLarge?"welcome_portrait_":"brand_portrait_";
   receiver.edit().putString(prefix+"uri",uri.toString()).putBoolean("brand_portrait_hidden",false).putFloat(prefix+"rotation",0f).putFloat(prefix+"zoom",1f).putFloat(prefix+"pan_x",0f).putFloat(prefix+"pan_y",0f).apply();
   loadPhoto(isLarge?large:small,isLarge);
  }
  layoutTargets();select(selected);
 }
 private Uri copyBackgroundToPrivateStorage(Uri source){
  if(source==null)return null;
  java.io.File target=new java.io.File(getFilesDir(),"welcome_background_custom.img");
  java.io.File temp=new java.io.File(getFilesDir(),"welcome_background_custom.tmp");
  try(java.io.InputStream in=getContentResolver().openInputStream(source);
      java.io.OutputStream out=new java.io.FileOutputStream(temp)){
   if(in==null)return null;byte[] buffer=new byte[16384];int count;
   while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
   out.flush();
   if(target.exists()&&!target.delete())return null;
   if(!temp.renameTo(target)){try(java.io.InputStream copy=new java.io.FileInputStream(temp);
       java.io.OutputStream dest=new java.io.FileOutputStream(target)){
       byte[] data=new byte[16384];int n;while((n=copy.read(data))!=-1)dest.write(data,0,n);
   }temp.delete();}
   return target.exists()&&target.length()>0?Uri.fromFile(target):null;
  }catch(Exception e){temp.delete();return null;}
 }
 private Uri savePickedImage(Uri source){
  if(source==null)return null;
  try{getContentResolver().takePersistableUriPermission(source,Intent.FLAG_GRANT_READ_URI_PERMISSION);return source;}catch(Exception ignored){}
  // ACTION_GET_CONTENT providers may grant temporary access only. Copy the
  // selected image into app-private storage so it survives leaving the editor.
  java.io.File target=new java.io.File(getFilesDir(),"welcome_image_"+System.currentTimeMillis()+".img");
  try(java.io.InputStream in=getContentResolver().openInputStream(source);
      java.io.OutputStream out=new java.io.FileOutputStream(target)){
   if(in==null)return null;byte[] buffer=new byte[16384];int count;
   while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
   out.flush();return Uri.fromFile(target);
  }catch(Exception e){return null;}
 }
 private void loadPhoto(ImageView target,boolean isLarge){
  String prefix=isLarge?"welcome_portrait_":"brand_portrait_";String uri=receiver.getString(prefix+"uri","");
  if(uri==null||uri.isEmpty()){
   target.setImageDrawable(null);target.setVisibility(View.VISIBLE);return;
  }
  try{target.setImageURI(Uri.parse(uri));target.setVisibility(View.VISIBLE);}catch(Exception e){target.setImageDrawable(null);target.setVisibility(View.VISIBLE);}
  target.setRotation(receiver.getFloat(prefix+"rotation",0f));float zoom=receiver.getFloat(prefix+"zoom",1f);target.setScaleX(zoom);target.setScaleY(zoom);
 }
 @Override public void onBackPressed(){finish();}
}
