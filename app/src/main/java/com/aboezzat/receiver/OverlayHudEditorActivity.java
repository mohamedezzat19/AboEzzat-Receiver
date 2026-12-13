package com.aboezzat.receiver;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.BitmapDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** Editor for the Gemini-designed static home HUD. */
public class OverlayHudEditorActivity extends Activity {
    private OverlayHudRenderer renderer;
    private Button applyButton;
    private SharedPreferences prefs;

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(OverlayHudRenderer.PREFS_NAME, MODE_PRIVATE);

        getWindow().setStatusBarColor(Color.rgb(3, 12, 32));
        getWindow().setNavigationBarColor(Color.rgb(3, 12, 32));

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.rgb(3, 12, 32));

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.setPadding(dp(10), dp(6), dp(10), dp(6));
        toolbar.setBackgroundColor(Color.rgb(13, 29, 53));

        Button back = new Button(this);
        back.setText("رجوع");
        back.setOnClickListener(v -> finish());
        toolbar.addView(back, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)));

        TextView title = new TextView(this);
        title.setText("محرر تصميم Gemini");
        title.setTextColor(Color.rgb(255, 242, 178));
        title.setTextSize(17f);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleParams = new LinearLayout.LayoutParams(0, dp(48), 1f);
        toolbar.addView(title, titleParams);

        applyButton = new Button(this);
        updateApplyButton();
        applyButton.setOnClickListener(v -> toggleHomeDesign());
        toolbar.addView(applyButton, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(48)));

        page.addView(toolbar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        FrameLayout preview = new FrameLayout(this);
        preview.setBackgroundColor(Color.rgb(3, 12, 32));

        ImageView background = new ImageView(this);
        background.setScaleType(ImageView.ScaleType.FIT_CENTER);
        background.setAdjustViewBounds(true);
        loadCurrentWelcomeBackground(background);
        preview.addView(background, new FrameLayout.LayoutParams(-1, -1));

        renderer = new OverlayHudRenderer(this);
        renderer.setEditMode(true);
        preview.addView(renderer, new FrameLayout.LayoutParams(-1, -1));

        page.addView(preview, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.15f));

        View panel = renderer.createEditorPanel(this);
        page.addView(panel, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1.85f));

        setContentView(page);
    }

    private void loadCurrentWelcomeBackground(ImageView target) {
        SharedPreferences design = getSharedPreferences("welcome_designer", MODE_PRIVATE);
        String asset = design.getString("background_asset", "");
        String uri = design.getString("background", "");

        if (asset != null && !asset.isEmpty()) {
            try (java.io.InputStream input = getAssets().open("welcome_backgrounds/" + asset)) {
                Bitmap bitmap = BitmapFactory.decodeStream(input);
                if (bitmap != null) {
                    target.setImageDrawable(new BitmapDrawable(getResources(), bitmap));
                    return;
                }
            } catch (Exception ignored) {
            }
        }

        if (uri != null && !uri.isEmpty()) {
            try {
                target.setImageURI(Uri.parse(uri));
                if (target.getDrawable() != null) return;
            } catch (Exception ignored) {
            }
        }
        target.setImageResource(R.drawable.welcome_background);
    }

    private void toggleHomeDesign() {
        boolean enabled = !prefs.getBoolean("show_on_home", false);
        prefs.edit().putBoolean("show_on_home", enabled).apply();
        updateApplyButton();
        Toast.makeText(this,
                enabled ? "تم تفعيل تصميم Gemini للشاشة الرئيسية" : "تم إيقاف تصميم Gemini عن الشاشة الرئيسية",
                Toast.LENGTH_SHORT).show();
    }

    private void updateApplyButton() {
        if (applyButton != null) {
            applyButton.setText(prefs.getBoolean("show_on_home", false)
                    ? "إيقافه" : "تفعيله");
        }
    }

    @Override
    public void onBackPressed() {
        finish();
    }
}
