package com.aboezzat.receiver;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;

/** Touch-friendly welcome layout editor. Element geometry is stored as normalized coordinates. */
public class WelcomeDesignerActivity extends Activity {
    private static final int PICK_BACKGROUND=4101, PICK_FRAME=4102;
    private FrameLayout stage;
    private ImageView background;
    private final ArrayList<JSONObject> elements=new ArrayList<>();
    private View selected;
    private int selectedIndex=-1;
    private SharedPreferences prefs;
    private int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+0.5f);}
    @Override public void onCreate(Bundle b){super.onCreate(b);
        prefs=getSharedPreferences("welcome_designer",MODE_PRIVATE);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);page.setBackgroundColor(Color.rgb(5,15,32));
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER);bar.setOrientation(LinearLayout.HORIZONTAL);
        addButton(bar,"＋ إطار",v->addFrame()); addButton(bar,"＋ نص",v->addText()); addButton(bar,"الخلفية",v->pick(PICK_BACKGROUND)); addButton(bar,"حذف",v->deleteSelected()); addButton(bar,"حفظ",v->save());
        page.addView(bar,new LinearLayout.LayoutParams(-1,dp(54)));
        stage=new FrameLayout(this);stage.setBackgroundColor(Color.BLACK);
        background=new ImageView(this);background.setScaleType(ImageView.ScaleType.FIT_XY);stage.addView(background,new FrameLayout.LayoutParams(-1,-1));
        page.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER);
        addButton(footer,"استعادة الخلفية الأصلية",v->{prefs.edit().remove("background").apply();background.setImageResource(R.drawable.welcome_background);});
        addButton(footer,"تعديل العنصر",v->editSelected());
        page.addView(footer,new LinearLayout.LayoutParams(-1,dp(52)));
        setContentView(page);load();
    }
    private interface Click{void run(View v);}
    private void addButton(LinearLayout row,String label,Click c){Button b=new Button(this);b.setText(label);b.setTextSize(12);b.setOnClickListener(c::run);row.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));}
    private void pick(int code){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("image/*");i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,code);}
    @Override protected void onActivityResult(int r,int result,Intent data){super.onActivityResult(r,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri u=data.getData();try{getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
        if(r==PICK_BACKGROUND){prefs.edit().putString("background",u.toString()).apply();background.setImageURI(u);}
        else if(r==PICK_FRAME&&selectedIndex>=0){try{elements.get(selectedIndex).put("uri",u.toString());render();save();}catch(Exception ignored){}}
    }
    private JSONObject item(String type,String text,float x,float y,float w,float h){JSONObject o=new JSONObject();try{o.put("type",type);o.put("text",text);o.put("x",x);o.put("y",y);o.put("w",w);o.put("h",h);}catch(Exception ignored){}return o;}
    private void addFrame(){JSONObject o=item("frame","",.35f,.35f,.30f,.28f);elements.add(o);selectedIndex=elements.size()-1;render();}
    private void addText(){EditText e=new EditText(this);e.setText("اكتب النص هنا");new AlertDialog.Builder(this).setTitle("إضافة نص").setView(e).setPositiveButton("إضافة",(d,w)->{elements.add(item("text",e.getText().toString(),.25f,.72f,.5f,.10f));selectedIndex=elements.size()-1;render();}).setNegativeButton("إلغاء",null).show();}
    private void editSelected(){if(selectedIndex<0||selectedIndex>=elements.size()){Toast.makeText(this,"اختار إطار أو نص الأول",Toast.LENGTH_SHORT).show();return;}JSONObject o=elements.get(selectedIndex);if("frame".equals(o.optString("type"))){pick(PICK_FRAME);return;}EditText e=new EditText(this);e.setText(o.optString("text"));new AlertDialog.Builder(this).setTitle("تعديل النص").setView(e).setPositiveButton("حفظ",(d,w)->{try{o.put("text",e.getText().toString());render();save();}catch(Exception ignored){}}).setNegativeButton("إلغاء",null).show();}
    private void deleteSelected(){if(selectedIndex>=0&&selectedIndex<elements.size()){elements.remove(selectedIndex);selectedIndex=-1;render();save();}}
    private void save(){JSONArray a=new JSONArray();for(JSONObject o:elements)a.put(o);prefs.edit().putString("elements",a.toString()).apply();Toast.makeText(this,"تم حفظ التصميم على الجهاز",Toast.LENGTH_SHORT).show();}
    private void load(){String bg=prefs.getString("background","");if(bg.isEmpty())background.setImageResource(R.drawable.welcome_background);else try{background.setImageURI(Uri.parse(bg));}catch(Exception e){background.setImageResource(R.drawable.welcome_background);}
        elements.clear();try{JSONArray a=new JSONArray(prefs.getString("elements","[]"));for(int i=0;i<a.length();i++)elements.add(a.getJSONObject(i));}catch(Exception ignored){}render();}
    private void render(){for(int i=stage.getChildCount()-1;i>=1;i--)stage.removeViewAt(i);selected=null;
        stage.post(()->{int sw=stage.getWidth(),sh=stage.getHeight();for(int i=0;i<elements.size();i++){final int index=i;JSONObject o=elements.get(i);boolean frame="frame".equals(o.optString("type"));View v;
            if(frame){FrameLayout holder=new FrameLayout(this);GradientDrawable border=new GradientDrawable();border.setShape(GradientDrawable.RECTANGLE);border.setColor(Color.WHITE);border.setStroke(dp(4),Color.rgb(237,177,55));holder.setBackground(border);ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.CENTER_CROP);String uri=o.optString("uri","");if(!uri.isEmpty())try{img.setImageURI(Uri.parse(uri));}catch(Exception ignored){}holder.addView(img,new FrameLayout.LayoutParams(-1,-1));v=holder;v.setOnClickListener(x->{selectedIndex=index;pick(PICK_FRAME);});}
            else{TextView t=new TextView(this);t.setText(o.optString("text"));t.setTextColor(Color.WHITE);t.setTextSize(22);t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);t.setGravity(Gravity.CENTER);t.setShadowLayer(4,1,2,Color.BLACK);t.setBackgroundColor(0x55301000);v=t;v.setOnClickListener(x->{selectedIndex=index;editSelected();});}
            float x=(float)o.optDouble("x",.2),y=(float)o.optDouble("y",.2),w=(float)o.optDouble("w",.3),h=(float)o.optDouble("h",.12);
            FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(Math.max(dp(54),(int)(sw*w)),Math.max(dp(42),(int)(sh*h)));p.leftMargin=(int)(sw*x);p.topMargin=(int)(sh*y);stage.addView(v,p);attachDrag(v,index);if(index==selectedIndex){v.setAlpha(.82f);selected=v;}
        }});
    }
    private void attachDrag(View v,int index){v.setOnTouchListener(new View.OnTouchListener(){float sx,sy,ox,oy;boolean moved;
        public boolean onTouch(View view,MotionEvent e){if(e.getAction()==MotionEvent.ACTION_DOWN){selectedIndex=index;sx=e.getRawX();sy=e.getRawY();FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)view.getLayoutParams();ox=p.leftMargin;oy=p.topMargin;moved=false;return true;}
        if(e.getAction()==MotionEvent.ACTION_MOVE){float dx=e.getRawX()-sx,dy=e.getRawY()-sy;if(Math.abs(dx)+Math.abs(dy)>dp(5))moved=true;if(moved){FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)view.getLayoutParams();p.leftMargin=Math.max(0,Math.min(stage.getWidth()-view.getWidth(),(int)(ox+dx)));p.topMargin=Math.max(0,Math.min(stage.getHeight()-view.getHeight(),(int)(oy+dy)));view.setLayoutParams(p);}return true;}
        if(e.getAction()==MotionEvent.ACTION_UP){if(moved){try{FrameLayout.LayoutParams p=(FrameLayout.LayoutParams)view.getLayoutParams();JSONObject o=elements.get(index);o.put("x",p.leftMargin/(float)Math.max(1,stage.getWidth()));o.put("y",p.topMargin/(float)Math.max(1,stage.getHeight()));save();}catch(Exception ignored){}}else if("text".equals(elements.get(index).optString("type")))editSelected();return true;}return true;}});}
}
