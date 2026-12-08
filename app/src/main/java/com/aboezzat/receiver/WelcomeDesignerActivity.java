package com.aboezzat.receiver;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public class WelcomeDesignerActivity extends Activity {
 private static final int BG=4101, PHOTO=4102;
 private FrameLayout stage; private ImageView background; private final ArrayList<JSONObject> items=new ArrayList<>();
 private int selected=-1; private SharedPreferences prefs; private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private JSONObject make(String type,float x,float y,float w,float h){JSONObject o=new JSONObject();try{o.put("type",type);o.put("x",x);o.put("y",y);o.put("w",w);o.put("h",h);o.put("style",0);o.put("coordSpace",1);o.put("text",type.equals("text")?"اكتب النص هنا":"");}catch(Exception ignored){}return o;}
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("welcome_designer",0);
  boolean phoneUi=getResources().getConfiguration().smallestScreenWidthDp<600;
  LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setBackgroundColor(Color.rgb(7,17,35));
  LinearLayout topTools=new LinearLayout(this);topTools.setOrientation(1);topTools.setPadding(dp(3),dp(2),dp(3),dp(2));
  addButtonRow(topTools,new String[]{"إطار +","نص +","الخلفية","الترحيب","بطاقة الاتصال"},new Act[]{v->add("frame"),v->add("text"),v->pick(BG),v->editGreeting(),v->editConnectionCard()});
  addButtonRow(topTools,new String[]{"تنسيق البطاقة","حذف","قوالبي","حفظ"},new Act[]{v->editCardStyle(),v->showDeleteOptions(),v->showTemplates(),v->save()});
  page.addView(topTools,new LinearLayout.LayoutParams(-1,dp(phoneUi?104:100)));
  stage=new FrameLayout(this);stage.setBackgroundColor(Color.BLACK);background=new ImageView(this);background.setScaleType(ImageView.ScaleType.FIT_CENTER);stage.addView(background,new FrameLayout.LayoutParams(-1,-1));
  page.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout bottomTools=new LinearLayout(this);bottomTools.setOrientation(1);bottomTools.setPadding(dp(3),dp(2),dp(3),dp(2));
  addButtonRow(bottomTools,new String[]{"الصورة الكبيرة","شكل الإطار","تغيير الصورة","تعديل النص"},new Act[]{v->{selected=-2;pick(PHOTO);},v->changeStyle(),v->pick(PHOTO),v->editText()});
  addButtonRow(bottomTools,new String[]{"حجم النص","استعادة الأصل"},new Act[]{v->changeTextSize(),v->{prefs.edit().remove("background").apply();background.setImageResource(R.drawable.welcome_background);}});
  page.addView(bottomTools,new LinearLayout.LayoutParams(-1,dp(phoneUi?104:100)));
  setContentView(page);load();
 }
 private interface Act{void go(View v);}
 private void addButtonRow(LinearLayout parent,String[] labels,Act[] actions){LinearLayout row=new LinearLayout(this);row.setOrientation(0);row.setGravity(Gravity.CENTER);for(int i=0;i<labels.length;i++){Button b=new Button(this);b.setText(labels[i]);b.setTextSize(10);b.setMinHeight(dp(44));b.setPadding(dp(2),0,dp(2),0);b.setSingleLine(false);b.setOnClickListener(actions[i]::go);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1f);lp.setMargins(dp(1),dp(1),dp(1),dp(1));row.addView(b,lp);}parent.addView(row,new LinearLayout.LayoutParams(-1,dp(49)));}
 private void pick(int r){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,r);}
 @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
  if(r==BG){prefs.edit().putString("background",u.toString()).apply();background.setImageURI(u);}
  if(r==PHOTO){try{boolean primaryPhoto=selected==-2||selected<0||(selected<items.size()&&isPrimaryPortraitSlot(items.get(selected)));if(primaryPhoto){getSharedPreferences("receiver_settings",0).edit().putString("welcome_portrait_uri",u.toString()).putFloat("welcome_portrait_rotation",0f).putFloat("welcome_portrait_zoom",1f).putFloat("welcome_portrait_pan_x",0f).putFloat("welcome_portrait_pan_y",0f).apply();}else if(selected<items.size()){items.get(selected).put("uri",u.toString());}selected=-1;render();save();}catch(Exception ignored){}}
 }
 private void add(String type){items.add(make(type,.30f,.32f,.34f,.25f));selected=items.size()-1;render();}
 private void editConnectionCard(){
  final String[] labels={"اسم التطبيق","حالة الاستقبال","عنوان IP","اسم المنفذ","النص السفلي"};
  final String[] keys={"card_brand","card_status","card_ip_label","card_port_label","card_hint"};
  final String[] defaults={"ABO EZZAT • RECEIVER","● الاستقبال يعمل...","IP الحالي:","PORT:","اتصل بنفس الشبكة"};
  new AlertDialog.Builder(this).setTitle("تحرير بطاقة الاتصال").setItems(labels,(dialog,which)->{
   EditText field=new EditText(this);field.setText(prefs.getString(keys[which],defaults[which]));
   new AlertDialog.Builder(this).setTitle(labels[which]).setView(field)
    .setPositiveButton("حفظ",(d,w)->{prefs.edit().putString(keys[which],field.getText().toString()).apply();toast("تم حفظ التعديل — سيظهر فور الرجوع للشاشة");})
    .setNegativeButton("إلغاء",null).show();
  }).show();
 }
 private void editCardStyle(){
  LinearLayout panel=new LinearLayout(this);panel.setPadding(dp(18),dp(8),dp(18),dp(8));panel.setOrientation(1);
  TextView sizeLabel=new TextView(this);sizeLabel.setText("حجم كتابة البطاقة");panel.addView(sizeLabel);
  SeekBar size=new SeekBar(this);size.setMax(150);size.setProgress(Math.round((prefs.getFloat("card_text_scale",1f)-.7f)/.01f));panel.addView(size);
  TextView colorLabel=new TextView(this);colorLabel.setText("لون الكتابة");panel.addView(colorLabel);
  Spinner colors=new Spinner(this);String[] names={"ذهبي وأبيض (الأصلي)","أبيض","ذهبي","أزرق فاتح"};colors.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,names));colors.setSelection(prefs.getInt("card_text_palette",0));panel.addView(colors);
  new AlertDialog.Builder(this).setTitle("تنسيق بطاقة الاتصال").setView(panel)
   .setPositiveButton("تطبيق وحفظ",(dialog,which)->{float scale=.7f+size.getProgress()*.01f;prefs.edit().putFloat("card_text_scale",scale).putInt("card_text_palette",colors.getSelectedItemPosition()).apply();toast("تم حفظ تنسيق البطاقة");})
   .setNegativeButton("إلغاء",null).show();
 }
 private void editGreeting(){EditText e=new EditText(this);e.setText(getSharedPreferences("receiver_settings",0).getString("welcome_greeting_override","أهلاً بك يا أبو عزت"));new AlertDialog.Builder(this).setTitle("نص الترحيب").setView(e).setPositiveButton("حفظ",(d,w)->{getSharedPreferences("receiver_settings",0).edit().putString("welcome_greeting_override",e.getText().toString()).apply();Toast.makeText(this,"تم حفظ نص الترحيب",0).show();}).setNegativeButton("إلغاء",null).show();}
 private void editText(){if(selected<0||selected>=items.size()||!"text".equals(items.get(selected).optString("type"))){toast("اختار إطار نص أولاً");return;}EditText e=new EditText(this);e.setText(items.get(selected).optString("text"));new AlertDialog.Builder(this).setTitle("تعديل النص").setView(e).setPositiveButton("حفظ",(d,w)->{try{items.get(selected).put("text",e.getText().toString());render();save();}catch(Exception ignored){}}).setNegativeButton("إلغاء",null).show();}
 private void changeStyle(){if(selected<0||selected>=items.size()||!"frame".equals(items.get(selected).optString("type"))){toast("اختار إطار صورة أولاً");return;}String[] names={"ذهبي دائري","ذهبي مربع","ذهبي بحواف دائرية","فضي دائري","بسيط بدون زخرفة"};new AlertDialog.Builder(this).setTitle("شكل الإطار").setItems(names,(d,n)->{try{items.get(selected).put("style",n);render();save();}catch(Exception ignored){}}).show();}
 private void changeTextSize(){if(selected<0||selected>=items.size()||!"text".equals(items.get(selected).optString("type"))){toast("اختار نصاً أولاً");return;}final String[] sizes={"صغير","متوسط","كبير","كبير جداً"};new AlertDialog.Builder(this).setTitle("حجم النص").setItems(sizes,(d,n)->{try{items.get(selected).put("textSize",new int[]{16,21,28,36}[n]);render();save();}catch(Exception ignored){}}).show();}
 private void showTemplates(){String raw=prefs.getString("templates","{}");org.json.JSONObject templates;try{templates=new org.json.JSONObject(raw);}catch(Exception e){templates=new org.json.JSONObject();}java.util.ArrayList<String> names=new java.util.ArrayList<>();java.util.Iterator<String> it=templates.keys();while(it.hasNext())names.add(it.next());String[] actions={"حفظ التصميم الحالي كقالب","فتح قالب محفوظ","حذف قالب"};new AlertDialog.Builder(this).setTitle("إدارة القوالب").setItems(actions,(dialog,which)->{if(which==0)saveTemplate();else if(which==1)chooseTemplate(false);else chooseTemplate(true);}).show();}
 private void saveTemplate(){EditText name=new EditText(this);name.setHint("اسم القالب");new AlertDialog.Builder(this).setTitle("حفظ قالب جديد").setView(name).setPositiveButton("حفظ",(d,w)->{String n=name.getText().toString().trim();if(n.isEmpty()){toast("اكتب اسم القالب");return;}try{org.json.JSONObject all=new org.json.JSONObject(prefs.getString("templates","{}"));org.json.JSONObject t=new org.json.JSONObject();t.put("background",prefs.getString("background",""));org.json.JSONArray a=new org.json.JSONArray();for(org.json.JSONObject item:items)a.put(new org.json.JSONObject(item.toString()));t.put("elements",a);all.put(n,t);prefs.edit().putString("templates",all.toString()).apply();toast("تم حفظ القالب: "+n);}catch(Exception e){toast("تعذر حفظ القالب");}}).setNegativeButton("إلغاء",null).show();}
 private void chooseTemplate(boolean delete){try{org.json.JSONObject all=new org.json.JSONObject(prefs.getString("templates","{}"));java.util.ArrayList<String> names=new java.util.ArrayList<>();java.util.Iterator<String> it=all.keys();while(it.hasNext())names.add(it.next());if(names.isEmpty()){toast("لا توجد قوالب محفوظة");return;}String[] labels=names.toArray(new String[0]);new AlertDialog.Builder(this).setTitle(delete?"اختار القالب للحذف":"اختار القالب لفتحه").setItems(labels,(d,n)->{String key=names.get(n);try{if(delete){all.remove(key);prefs.edit().putString("templates",all.toString()).apply();toast("تم حذف القالب");}else{org.json.JSONObject t=all.getJSONObject(key);items.clear();org.json.JSONArray a=t.optJSONArray("elements");if(a!=null)for(int i=0;i<a.length();i++)items.add(new org.json.JSONObject(a.getJSONObject(i).toString()));String bg=t.optString("background","");SharedPreferences.Editor ed=prefs.edit().putString("elements",new org.json.JSONArray(items).toString());if(bg.isEmpty())ed.remove("background");else ed.putString("background",bg);ed.apply();background.setImageResource(R.drawable.welcome_background);if(!bg.isEmpty())try{background.setImageURI(Uri.parse(bg));}catch(Exception ignored){}selected=-1;render();toast("تم فتح القالب");}}catch(Exception e){toast("تعذر تنفيذ العملية");}}).show();}catch(Exception e){toast("تعذر قراءة القوالب");}}
 private void showDeleteOptions(){
  String[] options={"حذف العنصر المحدد نهائياً","إزالة الخلفية المختارة والرجوع للأصل","حذف نص اسم التطبيق من البطاقة","حذف سطر الترحيب من البطاقة","حذف سطر حالة الاستقبال","حذف سطر عنوان IP","حذف سطر PORT","حذف النص السفلي من البطاقة","استعادة كل عناصر البطاقة"};
  new AlertDialog.Builder(this).setTitle("اختار ما تريد حذفه").setItems(options,(dialog,which)->{
   if(which==0){if(selected<0||selected>=items.size()){toast("اختار إطاراً أو نصاً أولاً");return;}new AlertDialog.Builder(this).setMessage("سيتم حذف العنصر المحدد نهائياً من التصميم المحفوظ.").setPositiveButton("حذف",(d,w)->remove()).setNegativeButton("إلغاء",null).show();return;}
   if(which==1){new AlertDialog.Builder(this).setMessage("إزالة الخلفية المختارة والعودة للخلفية الأصلية؟").setPositiveButton("حذف",(d,w)->{prefs.edit().remove("background").apply();background.setImageResource(R.drawable.welcome_background);toast("تمت استعادة الخلفية الأصلية");}).setNegativeButton("إلغاء",null).show();return;}
   if(which==8){prefs.edit().remove("hide_card_brand").remove("hide_card_greeting").remove("hide_card_status").remove("hide_card_ip").remove("hide_card_port").remove("hide_card_hint").apply();toast("تمت استعادة عناصر البطاقة");return;}
   String[] keys={"hide_card_brand","hide_card_greeting","hide_card_status","hide_card_ip","hide_card_port","hide_card_hint"};
   String key=keys[which-2];prefs.edit().putBoolean(key,true).apply();toast("تم حذف العنصر من بطاقة الاتصال");
  }).show();
 }
 private void remove(){if(selected>=0&&selected<items.size()){items.remove(selected);selected=-1;render();save();}}
 private void save(){JSONArray a=new JSONArray();for(JSONObject o:items)a.put(o);prefs.edit().putString("elements",a.toString()).apply();toast("تم حفظ التصميم");}
 private void load(){String u=prefs.getString("background","");if(u.isEmpty())background.setImageResource(R.drawable.welcome_background);else try{background.setImageURI(Uri.parse(u));}catch(Exception e){background.setImageResource(R.drawable.welcome_background);}
  try{JSONArray a=new JSONArray(prefs.getString("elements","[]"));for(int i=0;i<a.length();i++)items.add(a.getJSONObject(i));}catch(Exception ignored){}render();}
 private android.graphics.RectF imageRect(){if(background==null||background.getDrawable()==null)return new android.graphics.RectF();int iw=background.getDrawable().getIntrinsicWidth(),ih=background.getDrawable().getIntrinsicHeight(),vw=stage.getWidth(),vh=stage.getHeight();if(iw<=0||ih<=0||vw<=0||vh<=0)return new android.graphics.RectF();float s=Math.min(vw/(float)iw,vh/(float)ih),w=iw*s,h=ih*s;return new android.graphics.RectF((vw-w)/2f,(vh-h)/2f,(vw+w)/2f,(vh+h)/2f);}
 private boolean isPrimaryPortraitSlot(JSONObject o){if(!"frame".equals(o.optString("type")))return false;float x=(float)o.optDouble("x",.2),y=(float)o.optDouble("y",.2),w=(float)o.optDouble("w",.3),h=(float)o.optDouble("h",.2);float cx=x+w/2f,cy=y+h/2f;return Math.abs(cx-.484f)<.17f&&Math.abs(cy-.275f)<.17f&&w>=.20f&&w<=.50f&&h>=.20f&&h<=.50f;}
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 private void render(){
  while(stage.getChildCount()>1)stage.removeViewAt(1);
  stage.post(()->{
   android.graphics.RectF area=imageRect();if(area.width()<=0||area.height()<=0)return;
   int sw=stage.getWidth(),sh=stage.getHeight();
   // Convert older full-canvas coordinates once into coordinates relative to the actual fitted artwork.
   for(JSONObject old:items){if(old.optInt("coordSpace",0)==1)continue;float ox=(float)old.optDouble("x",.2)*sw,oy=(float)old.optDouble("y",.2)*sh,ow=(float)old.optDouble("w",.3)*sw,oh=(float)old.optDouble("h",.2)*sh;try{old.put("x",Math.max(0,(ox-area.left)/area.width()));old.put("y",Math.max(0,(oy-area.top)/area.height()));old.put("w",Math.min(1,ow/area.width()));old.put("h",Math.min(1,oh/area.height()));old.put("coordSpace",1);}catch(Exception ignored){}}
   String primaryUri=getSharedPreferences("receiver_settings",0).getString("welcome_portrait_uri","");
   if(primaryUri!=null&&!primaryUri.isEmpty()){ImageView primary=new ImageView(this);primary.setScaleType(ImageView.ScaleType.CENTER_CROP);try{primary.setImageURI(Uri.parse(primaryUri));}catch(Exception ignored){}GradientDrawable circle=new GradientDrawable();circle.setShape(GradientDrawable.OVAL);circle.setColor(Color.TRANSPARENT);primary.setBackground(circle);primary.setClipToOutline(true);int d=Math.round(area.width()*.334f);FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(d,d);pp.gravity=Gravity.TOP|Gravity.LEFT;stage.addView(primary,pp);primary.setX(area.left+area.width()*.319f);primary.setY(area.top+area.height()*.108f);}
   for(int n=0;n<items.size();n++){
    final int ix=n;JSONObject o=items.get(n);if(isPrimaryPortraitSlot(o))continue;int style=o.optInt("style",0);boolean frame="frame".equals(o.optString("type"));FrameLayout box=new FrameLayout(this);
    float radius=(style==0||style==3)?Math.min(area.width()*(float)o.optDouble("w",.3),area.height()*(float)o.optDouble("h",.2))/2f:style==2?dp(18):style==1?dp(3):0f;
    GradientDrawable border=new GradientDrawable();border.setColor(Color.TRANSPARENT);if(style==0||style==3)border.setShape(GradientDrawable.OVAL);else border.setCornerRadius(radius);int stroke=style==3?Color.LTGRAY:style==4?Color.WHITE:Color.rgb(238,177,55);border.setStroke(frame?(style==4?dp(2):dp(5)):dp(1),stroke);box.setBackground(border);box.setClipToOutline(true);
    if(frame){
     FrameLayout photoClip=new FrameLayout(this);GradientDrawable clip=new GradientDrawable();clip.setColor(Color.TRANSPARENT);if(style==0||style==3)clip.setShape(GradientDrawable.OVAL);else clip.setCornerRadius(Math.max(0,radius-dp(style==4?0:7)));photoClip.setBackground(clip);photoClip.setClipToOutline(true);
     int inset=style==4?0:dp(7);FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-1);cp.setMargins(inset,inset,inset,inset);box.addView(photoClip,cp);
     ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);String u=o.optString("uri","");if(!u.isEmpty())try{img.setImageURI(Uri.parse(u));}catch(Exception ignored){}photoClip.addView(img,new FrameLayout.LayoutParams(-1,-1));
    }else{TextView t=new TextView(this);t.setText(o.optString("text"));t.setTextColor(Color.WHITE);t.setTextSize((float)o.optDouble("textSize",21));t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setGravity(Gravity.CENTER);box.addView(t,new FrameLayout.LayoutParams(-1,-1));}
    int w=Math.max(dp(60),Math.round(area.width()*(float)o.optDouble("w",.3))),h=Math.max(dp(45),Math.round(area.height()*(float)o.optDouble("h",.2)));
    // Circular styles must remain true circles even when the saved box was resized unevenly.
    if(frame&&(style==0||style==3)){int diameter=Math.min(w,h);w=diameter;h=diameter;}
    FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(w,h);p.gravity=Gravity.TOP|Gravity.LEFT;stage.addView(box,p);box.setX(area.left+area.width()*(float)o.optDouble("x",.2));box.setY(area.top+area.height()*(float)o.optDouble("y",.2));box.setAlpha(ix==selected?.82f:1f);drag(box,ix);
    if(frame){TextView resize=new TextView(this);resize.setText("◢");resize.setTextColor(Color.BLACK);resize.setBackgroundColor(0xffe8b64c);resize.setGravity(Gravity.CENTER);FrameLayout.LayoutParams rp=new FrameLayout.LayoutParams(dp(28),dp(28),Gravity.RIGHT|Gravity.BOTTOM);box.addView(resize,rp);resize.setOnTouchListener((v,e)->resize(e,box,ix));}
   }
   saveQuietly();
  });
 }
 private void saveQuietly(){JSONArray a=new JSONArray();for(JSONObject o:items)a.put(o);prefs.edit().putString("elements",a.toString()).apply();}
 private void drag(View view,int ix){view.setOnTouchListener((v,e)->{android.graphics.RectF area=imageRect();if(area.width()<=0||area.height()<=0)return true;if(e.getAction()==0){selected=ix;v.setAlpha(.82f);v.setTag(new float[]{e.getRawX(),e.getRawY(),v.getX(),v.getY()});return true;}if(e.getAction()==2){float[] a=(float[])v.getTag();float x=Math.max(area.left,Math.min(area.right-v.getWidth(),a[2]+e.getRawX()-a[0]));float y=Math.max(area.top,Math.min(area.bottom-v.getHeight(),a[3]+e.getRawY()-a[1]));v.setX(x);v.setY(y);return true;}if(e.getAction()==1){try{JSONObject o=items.get(ix);o.put("x",(v.getX()-area.left)/area.width());o.put("y",(v.getY()-area.top)/area.height());o.put("coordSpace",1);save();}catch(Exception ignored){}return true;}return true;});}
 private boolean resize(MotionEvent e,View box,int ix){
  android.graphics.RectF area=imageRect();if(area.width()<=0||area.height()<=0)return true;
  if(e.getAction()==0){box.setTag(new float[]{e.getRawX(),e.getRawY(),box.getWidth(),box.getHeight()});selected=ix;return true;}
  if(e.getAction()==2){float[] a=(float[])box.getTag();int maxW=Math.max(dp(60),(int)(area.right-box.getX())),maxH=Math.max(dp(45),(int)(area.bottom-box.getY()));int w=Math.max(dp(60),Math.min(maxW,(int)(a[2]+e.getRawX()-a[0]))),h=Math.max(dp(45),Math.min(maxH,(int)(a[3]+e.getRawY()-a[1])));FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)box.getLayoutParams();p.width=w;p.height=h;box.setLayoutParams(p);return true;}
  if(e.getAction()==1){try{JSONObject o=items.get(ix);int finalW=box.getWidth(),finalH=box.getHeight();if(o.optInt("style",0)==0||o.optInt("style",0)==3){int diameter=Math.min(finalW,finalH);finalW=diameter;finalH=diameter;FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)box.getLayoutParams();p.width=diameter;p.height=diameter;box.setLayoutParams(p);}o.put("w",finalW/area.width());o.put("h",finalH/area.height());o.put("coordSpace",1);save();}catch(Exception ignored){}return true;}
  return true;
 }

}
