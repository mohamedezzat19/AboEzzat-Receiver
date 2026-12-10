package com.aboezzat.receiver;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

public class WelcomeDesignerActivity extends Activity {
 private static final int BG=4101, PHOTO=4102, LARGE_PHOTO=4103;
 private FrameLayout stage; private ImageView background, largePortraitPreview;
 private TextView brandPreview,brandSubtitlePreview,statusHeadingPreview,statusHintPreview,greetingPreview,remembrancePreview;
 private final ArrayList<JSONObject> items=new ArrayList<>();
 private int selected=-1; private SharedPreferences prefs; private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private JSONObject make(String type,float x,float y,float w,float h){JSONObject o=new JSONObject();try{o.put("type",type);o.put("x",x);o.put("y",y);o.put("w",w);o.put("h",h);o.put("style",0);o.put("coordSpace",1);o.put("text",type.equals("text")?"اكتب النص هنا":"");}catch(Exception ignored){}return o;}
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("welcome_designer",0);
  getWindow().setStatusBarColor(Color.rgb(5,12,27));getWindow().setNavigationBarColor(Color.rgb(5,12,27));
  LinearLayout page=new LinearLayout(this);page.setOrientation(1);page.setBackgroundColor(Color.rgb(5,12,27));
  LinearLayout top=new LinearLayout(this);top.setGravity(Gravity.CENTER_VERTICAL);top.setPadding(dp(12),dp(5),dp(12),dp(5));top.setBackgroundColor(Color.rgb(12,25,46));
  TextView title=new TextView(this);title.setText("محرر شاشة الترحيب");title.setTextColor(0xffffd36a);title.setTextSize(16);title.setTypeface(Typeface.DEFAULT,Typeface.BOLD);title.setGravity(Gravity.CENTER_VERTICAL);
  top.addView(title,new LinearLayout.LayoutParams(0,dp(44),1));
  button(top,"الخلفية",v->pick(BG));button(top,"تم",v->{save();finish();});
  page.addView(top,new LinearLayout.LayoutParams(-1,dp(54)));
  stage=new FrameLayout(this);stage.setBackgroundColor(Color.rgb(5,12,27));
  background=new ImageView(this);background.setScaleType(ImageView.ScaleType.FIT_CENTER);stage.addView(background,new FrameLayout.LayoutParams(-1,-1));
  largePortraitPreview=new ImageView(this);largePortraitPreview.setScaleType(ImageView.ScaleType.CENTER_CROP);
  GradientDrawable portraitClip=new GradientDrawable();portraitClip.setShape(GradientDrawable.OVAL);portraitClip.setColor(Color.TRANSPARENT);
  largePortraitPreview.setBackground(portraitClip);largePortraitPreview.setClipToOutline(true);stage.addView(largePortraitPreview,new FrameLayout.LayoutParams(1,1));
  int previewHeight=Math.round(getResources().getDisplayMetrics().widthPixels*9f/16f);
  LinearLayout.LayoutParams previewParams=new LinearLayout.LayoutParams(-1,previewHeight);previewParams.gravity=Gravity.CENTER_HORIZONTAL;page.addView(stage,previewParams);
  brandPreview=previewText(prefs.getString("brand_text","Abo Ezzat"),0xfff7c452,true);
  brandSubtitlePreview=previewText(prefs.getString("brand_subtitle","R E C E I V E R"),0xffe8ecf5,false);
  statusHeadingPreview=previewText(prefs.getString("status_heading","جهاز الاستقبال جاهز"),Color.WHITE,true);
  statusHintPreview=previewText(prefs.getString("status_hint","في انتظار الرابط من جهازك"),0xffe6ebf5,false);
  greetingPreview=previewText(getSharedPreferences("receiver_settings",0).getString("welcome_greeting_override","أهلاً بك يا أبو عزت"),0xfff4c65b,true);
  remembrancePreview=previewText(prefs.getString("remembrance_text","سبحان الله وبحمده سبحان الله العظيم"),0xffffebbe,true);
  stage.addView(brandPreview,new FrameLayout.LayoutParams(1,1));stage.addView(brandSubtitlePreview,new FrameLayout.LayoutParams(1,1));
  stage.addView(statusHeadingPreview,new FrameLayout.LayoutParams(1,1));stage.addView(statusHintPreview,new FrameLayout.LayoutParams(1,1));
  stage.addView(greetingPreview,new FrameLayout.LayoutParams(1,1));stage.addView(remembrancePreview,new FrameLayout.LayoutParams(1,1));
  TextView hint=new TextView(this);hint.setText("اضغط على أي كتابة أو عنصر لتعديله • اسحب العنصر لتغيير مكانه");hint.setTextColor(0xffc5d0e2);hint.setTextSize(12);hint.setGravity(Gravity.CENTER);hint.setPadding(dp(8),dp(12),dp(8),dp(12));page.addView(hint,new LinearLayout.LayoutParams(-1,dp(48)));
  View space=new View(this);page.addView(space,new LinearLayout.LayoutParams(-1,0,1));setContentView(page);setupEmptySpaceGesture();load();
 }
 private interface Act{void go(View v);}
 private void button(LinearLayout row,String label,Act action){
  TextView b=new TextView(this);b.setText(label);b.setTextColor(0xffffe3a0);b.setTextSize(13);b.setTypeface(Typeface.DEFAULT,Typeface.BOLD);b.setGravity(Gravity.CENTER);
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xff183354);bg.setCornerRadius(dp(12));bg.setStroke(dp(1),0xffb98a35);b.setBackground(bg);b.setPadding(dp(16),0,dp(16),0);b.setOnClickListener(action::go);
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(40));p.setMargins(dp(4),0,dp(4),0);row.addView(b,p);
 }
 private void showCardOptions(){new AlertDialog.Builder(this).setTitle("إعدادات بطاقة الاتصال").setItems(new String[]{"تعديل كلمات البطاقة","تنسيق البطاقة"},(d,n)->{if(n==0)editConnectionCard();else editCardStyle();}).show();}
 private void pick(int r){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,r);}
 @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
  if(r==BG){prefs.edit().putString("background",u.toString()).apply();background.setImageURI(u);background.post(()->{render();updateLargePortraitPreview();});toast("تم تغيير الخلفية مع الاحتفاظ بالنصوص والإطارات والصور المستقلة");}
  if(r==LARGE_PHOTO){getSharedPreferences("receiver_settings",0).edit().putString("welcome_portrait_uri",u.toString()).putFloat("welcome_portrait_rotation",0f).putFloat("welcome_portrait_zoom",1f).putFloat("welcome_portrait_pan_x",0f).putFloat("welcome_portrait_pan_y",0f).apply();updateLargePortraitPreview();toast("تم تغيير الصورة الكبيرة مع الحفاظ على إطارها الأصلي");}
  if(r==PHOTO&&selected>=0){try{items.get(selected).put("uri",u.toString());render();save();}catch(Exception ignored){}}
 }
 private void add(String type){items.add(make(type,.30f,.32f,.34f,.25f));selected=items.size()-1;render();}
 private void addPresetText(String value,float x,float y,float w,float h,int size,int color){JSONObject o=make("text",x,y,w,h);try{o.put("text",value);o.put("textSize",size);o.put("textColor",color);}catch(Exception ignored){}items.add(o);selected=items.size()-1;render();save();toast("تمت إضافة نص مستقل؛ يمكنك سحبه وتعديله وحذفه");}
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
 private TextView previewText(String value,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextColor(color);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));t.setGravity(Gravity.CENTER);t.setIncludeFontPadding(false);t.setShadowLayer(dp(2),0,dp(1),0x96000000);return t;}
 private void editPreviewText(TextView view){
  final String key;final String fallback;final SharedPreferences target;
  if(view==brandPreview){key="brand_text";fallback="Abo Ezzat";target=prefs;}
  else if(view==brandSubtitlePreview){key="brand_subtitle";fallback="R E C E I V E R";target=prefs;}
  else if(view==statusHeadingPreview){key="status_heading";fallback="جهاز الاستقبال جاهز";target=prefs;}
  else if(view==statusHintPreview){key="status_hint";fallback="في انتظار الرابط من جهازك";target=prefs;}
  else if(view==greetingPreview){key="welcome_greeting_override";fallback="أهلاً بك يا أبو عزت";target=getSharedPreferences("receiver_settings",0);}
  else{key="remembrance_text";fallback="سبحان الله وبحمده سبحان الله العظيم";target=prefs;}
  EditText input=new EditText(this);input.setSingleLine(false);input.setText(target.getString(key,fallback));input.setTextColor(Color.WHITE);
  new AlertDialog.Builder(this).setTitle("تعديل النص المحدد").setView(input).setPositiveButton("حفظ",(dialog,which)->{String value=input.getText().toString();target.edit().putString(key,value).apply();view.setText(value);toast("تم حفظ النص");}).setNegativeButton("إلغاء",null).show();
 }
 private void editWelcomeTexts(){
  String[] labels={"اسم التطبيق بجوار التلفزيون","كلمة RECEIVER أسفل الاسم","عنوان الحالة بجوار الواي فاي","السطر الثاني بجوار الواي فاي","عبارة الترحيب","الذكر أسفل الشاشة"};
  String[] keys={"brand_text","brand_subtitle","status_heading","status_hint","welcome_greeting_override","remembrance_text"};
  String[] defaults={"Abo Ezzat","R E C E I V E R","جهاز الاستقبال جاهز","في انتظار الرابط من جهازك","أهلاً بك يا أبو عزت","سبحان الله وبحمده سبحان الله العظيم"};
  new AlertDialog.Builder(this).setTitle("تعديل كتابات الشاشة").setItems(labels,(d,n)->{
   SharedPreferences target=n==4?getSharedPreferences("receiver_settings",0):prefs;
   EditText field=new EditText(this);field.setText(target.getString(keys[n],defaults[n]));
   new AlertDialog.Builder(this).setTitle(labels[n]).setView(field).setPositiveButton("حفظ",(dd,ww)->{
    target.edit().putString(keys[n],field.getText().toString()).apply();
    if(n==4)greetingPreview.setText(field.getText().toString());
    else if(n==0)brandPreview.setText(field.getText().toString());
    else if(n==1)brandSubtitlePreview.setText(field.getText().toString());
    else if(n==2)statusHeadingPreview.setText(field.getText().toString());
    else if(n==3)statusHintPreview.setText(field.getText().toString());
    else remembrancePreview.setText(field.getText().toString());
    toast("تم حفظ النص بشكل مستقل");
   }).setNegativeButton("إلغاء",null).show();
  }).show();
 }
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
  try{JSONArray a=new JSONArray(prefs.getString("elements","[]"));for(int i=0;i<a.length();i++)items.add(a.getJSONObject(i));}catch(Exception ignored){}render();updateLargePortraitPreview();}
 private void updateLargePortraitPreview(){if(stage==null||largePortraitPreview==null||background==null)return;stage.post(()->{android.graphics.RectF a=imageRect();if(a.width()<=0||a.height()<=0)return;// The reference artwork is 1344x756. These normalized bounds target the clear inner aperture,
  // leaving the gold ring and the lower-left floral ornament unobstructed.
  int d=Math.round(a.width()*.310f);FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(d,d);p.gravity=Gravity.TOP|Gravity.LEFT;largePortraitPreview.setLayoutParams(p);
  largePortraitPreview.setX(a.left+a.width()*.342f);largePortraitPreview.setY(a.top+a.height()*.120f);String uri=getSharedPreferences("receiver_settings",0).getString("welcome_portrait_uri","");largePortraitPreview.setVisibility(uri.isEmpty()?View.GONE:View.VISIBLE);if(!uri.isEmpty())try{largePortraitPreview.setImageURI(Uri.parse(uri));largePortraitPreview.setRotation(getSharedPreferences("receiver_settings",0).getFloat("welcome_portrait_rotation",0f));float zoom=getSharedPreferences("receiver_settings",0).getFloat("welcome_portrait_zoom",1f);largePortraitPreview.setScaleX(zoom);largePortraitPreview.setScaleY(zoom);float panScale=d/(float)dp(220);largePortraitPreview.setTranslationX(getSharedPreferences("receiver_settings",0).getFloat("welcome_portrait_pan_x",0f)*panScale);largePortraitPreview.setTranslationY(getSharedPreferences("receiver_settings",0).getFloat("welcome_portrait_pan_y",0f)*panScale);}catch(Exception ignored){largePortraitPreview.setVisibility(View.GONE);}updateEditableTextPreview(a);});}

 private void updateEditableTextPreview(android.graphics.RectF a){
  placePreviewText(brandPreview,a,.132f,.086f,.180f,.070f,.033f,1);
  placePreviewText(brandSubtitlePreview,a,.156f,.145f,.145f,.035f,.018f,1);
  placePreviewText(statusHeadingPreview,a,.795f,.086f,.170f,.052f,.024f,1);
  placePreviewText(statusHintPreview,a,.790f,.132f,.180f,.050f,.020f,1);
  placePreviewText(greetingPreview,a,.255f,.681f,.490f,.112f,.050f,1);
  placePreviewText(remembrancePreview,a,.255f,.865f,.490f,.075f,.034f,1);
 }
 private void placePreviewText(TextView v,android.graphics.RectF a,float x,float y,float w,float h,float fs,int lines){
  if(v==null)return;FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.round(a.width()*w),Math.round(a.height()*h));p.gravity=Gravity.TOP|Gravity.LEFT;v.setLayoutParams(p);v.setX(a.left+a.width()*x);v.setY(a.top+a.height()*y);v.setTextSize(TypedValue.COMPLEX_UNIT_PX,Math.max(dp(10),a.width()*fs));v.setMaxLines(lines);v.setSingleLine(lines==1);v.setEllipsize(android.text.TextUtils.TruncateAt.END);v.setClickable(true);v.setOnClickListener(view->editPreviewText(v));v.bringToFront();
 }
 private android.graphics.RectF imageRect(){if(background==null||background.getDrawable()==null)return new android.graphics.RectF();int iw=background.getDrawable().getIntrinsicWidth(),ih=background.getDrawable().getIntrinsicHeight(),vw=stage.getWidth(),vh=stage.getHeight();if(iw<=0||ih<=0||vw<=0||vh<=0)return new android.graphics.RectF();float s=Math.min(vw/(float)iw,vh/(float)ih),w=iw*s,h=ih*s;return new android.graphics.RectF((vw-w)/2f,(vh-h)/2f,(vw+w)/2f,(vh+h)/2f);}
 private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
 private void render(){
  // Keep the background, automatic portrait layer, and five editable text previews.
  while(stage.getChildCount()>8)stage.removeViewAt(8);
  stage.post(()->{
   android.graphics.RectF area=imageRect();if(area.width()<=0||area.height()<=0)return;
   int sw=stage.getWidth(),sh=stage.getHeight();
   // Convert older full-canvas coordinates once into coordinates relative to the actual fitted artwork.
   for(JSONObject old:items){if(old.optInt("coordSpace",0)==1)continue;float ox=(float)old.optDouble("x",.2)*sw,oy=(float)old.optDouble("y",.2)*sh,ow=(float)old.optDouble("w",.3)*sw,oh=(float)old.optDouble("h",.2)*sh;try{old.put("x",Math.max(0,(ox-area.left)/area.width()));old.put("y",Math.max(0,(oy-area.top)/area.height()));old.put("w",Math.min(1,ow/area.width()));old.put("h",Math.min(1,oh/area.height()));old.put("coordSpace",1);}catch(Exception ignored){}}
   for(int n=0;n<items.size();n++){
    final int ix=n;JSONObject o=items.get(n);int style=o.optInt("style",0);boolean frame="frame".equals(o.optString("type"));FrameLayout box=new FrameLayout(this);
    float radius=(style==0||style==3)?Math.min(area.width()*(float)o.optDouble("w",.3),area.height()*(float)o.optDouble("h",.2))/2f:style==2?dp(18):style==1?dp(3):0f;
    GradientDrawable border=new GradientDrawable();border.setColor(Color.TRANSPARENT);if(style==0||style==3)border.setShape(GradientDrawable.OVAL);else border.setCornerRadius(radius);int stroke=style==3?Color.LTGRAY:style==4?Color.WHITE:Color.rgb(238,177,55);border.setStroke(frame?(style==4?dp(2):dp(5)):dp(1),stroke);box.setBackground(border);box.setClipToOutline(true);
    if(frame){
     FrameLayout photoClip=new FrameLayout(this);GradientDrawable clip=new GradientDrawable();clip.setColor(Color.TRANSPARENT);if(style==0||style==3)clip.setShape(GradientDrawable.OVAL);else clip.setCornerRadius(Math.max(0,radius-dp(style==4?0:7)));photoClip.setBackground(clip);photoClip.setClipToOutline(true);
     int inset=style==4?0:dp(7);FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-1,-1);cp.setMargins(inset,inset,inset,inset);box.addView(photoClip,cp);
     ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);String u=o.optString("uri","");if(!u.isEmpty())try{img.setImageURI(Uri.parse(u));}catch(Exception ignored){}photoClip.addView(img,new FrameLayout.LayoutParams(-1,-1));
    }else{TextView t=new TextView(this);t.setText(o.optString("text"));t.setTextColor(o.optInt("textColor",Color.WHITE));t.setTextSize((float)o.optDouble("textSize",21));t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setGravity(Gravity.CENTER);box.addView(t,new FrameLayout.LayoutParams(-1,-1));}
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
 private void setupEmptySpaceGesture(){
  final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
  final boolean[] fired={false};final float[] down={0f,0f};
  final Runnable openBackgroundPicker=()->{fired[0]=true;pick(BG);};
  stage.setOnTouchListener((v,e)->{
   if(e.getAction()==android.view.MotionEvent.ACTION_DOWN){fired[0]=false;down[0]=e.getRawX();down[1]=e.getRawY();handler.removeCallbacks(openBackgroundPicker);handler.postDelayed(openBackgroundPicker,650L);return true;}
   if(e.getAction()==android.view.MotionEvent.ACTION_MOVE){float dx=e.getRawX()-down[0],dy=e.getRawY()-down[1];if((dx*dx+dy*dy)>dp(18)*dp(18))handler.removeCallbacks(openBackgroundPicker);return true;}
   if(e.getAction()==android.view.MotionEvent.ACTION_UP||e.getAction()==android.view.MotionEvent.ACTION_CANCEL){handler.removeCallbacks(openBackgroundPicker);return true;}
   return true;
  });
 }
 private void showElementActions(int ix){
  if(ix<0||ix>=items.size())return;selected=ix;JSONObject item=items.get(ix);boolean frame="frame".equals(item.optString("type"));
  String[] actions=frame?new String[]{"تغيير الصورة داخل الإطار","تغيير شكل الإطار","حذف العنصر"}:new String[]{"تعديل النص","تغيير حجم النص","حذف العنصر"};
  new AlertDialog.Builder(this).setTitle("تعديل العنصر المحدد").setItems(actions,(d,n)->{
   selected=ix;
   if(frame){if(n==0)pick(PHOTO);else if(n==1)changeStyle();else remove();}
   else{if(n==0)editText();else if(n==1)changeTextSize();else remove();}
  }).show();
 }
 private void drag(View view,int ix){
  final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
  final boolean[] longPressed={false};final float[] down={0f,0f};
  final Runnable longPress=()->{longPressed[0]=true;showElementActions(ix);};
  view.setOnTouchListener((v,e)->{
   android.graphics.RectF area=imageRect();if(area.width()<=0||area.height()<=0)return true;
   if(e.getAction()==android.view.MotionEvent.ACTION_DOWN){
    selected=ix;longPressed[0]=false;down[0]=e.getRawX();down[1]=e.getRawY();v.setAlpha(.82f);
    v.setTag(new float[]{e.getRawX(),e.getRawY(),v.getX(),v.getY()});
    handler.removeCallbacks(longPress);handler.postDelayed(longPress,650L);return true;
   }
   if(e.getAction()==android.view.MotionEvent.ACTION_MOVE){
    float dx=e.getRawX()-down[0],dy=e.getRawY()-down[1];
    if((dx*dx+dy*dy)>dp(12)*dp(12))handler.removeCallbacks(longPress);
    float[] a=(float[])v.getTag();float x=Math.max(area.left,Math.min(area.right-v.getWidth(),a[2]+e.getRawX()-a[0]));float y=Math.max(area.top,Math.min(area.bottom-v.getHeight(),a[3]+e.getRawY()-a[1]));v.setX(x);v.setY(y);return true;
   }
   if(e.getAction()==android.view.MotionEvent.ACTION_UP||e.getAction()==android.view.MotionEvent.ACTION_CANCEL){
    handler.removeCallbacks(longPress);v.setAlpha(1f);if(longPressed[0])return true;
    float dx=e.getRawX()-down[0],dy=e.getRawY()-down[1];
    if((dx*dx+dy*dy)<=dp(12)*dp(12)){showElementActions(ix);return true;}
    try{JSONObject o=items.get(ix);o.put("x",(v.getX()-area.left)/area.width());o.put("y",(v.getY()-area.top)/area.height());o.put("coordSpace",1);save();}catch(Exception ignored){}
    return true;
   }
   return true;
  });
 }
 private boolean resize(MotionEvent e,View box,int ix){
  android.graphics.RectF area=imageRect();if(area.width()<=0||area.height()<=0)return true;
  if(e.getAction()==0){box.setTag(new float[]{e.getRawX(),e.getRawY(),box.getWidth(),box.getHeight()});selected=ix;return true;}
  if(e.getAction()==2){float[] a=(float[])box.getTag();int maxW=Math.max(dp(60),(int)(area.right-box.getX())),maxH=Math.max(dp(45),(int)(area.bottom-box.getY()));int w=Math.max(dp(60),Math.min(maxW,(int)(a[2]+e.getRawX()-a[0]))),h=Math.max(dp(45),Math.min(maxH,(int)(a[3]+e.getRawY()-a[1])));FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)box.getLayoutParams();p.width=w;p.height=h;box.setLayoutParams(p);return true;}
  if(e.getAction()==1){try{JSONObject o=items.get(ix);int finalW=box.getWidth(),finalH=box.getHeight();if(o.optInt("style",0)==0||o.optInt("style",0)==3){int diameter=Math.min(finalW,finalH);finalW=diameter;finalH=diameter;FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)box.getLayoutParams();p.width=diameter;p.height=diameter;box.setLayoutParams(p);}o.put("w",finalW/area.width());o.put("h",finalH/area.height());o.put("coordSpace",1);save();}catch(Exception ignored){}return true;}
  return true;
 }

}
