package com.aboezzat.receiver;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Build;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextDirectionHeuristic;
import android.text.TextDirectionHeuristics;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;

import androidx.core.text.BidiFormatter;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class OverlayHudRenderer extends View {

    public static final String PREFS_NAME = "overlay_hud_designer_prefs";
    private static final String KEY_ELEMENTS_V2 = "hud_elements_v2";
    private static final String KEY_ELEMENTS_JSON = "hud_elements_v3";
    private static final int MAX_UNDO_STEPS = 30;

    public static final String FONT_SANS = "sans-serif";
    public static final String FONT_SERIF = "serif";
    public static final String FONT_MONOSPACE = "monospace";

    public static final String TYPE_FLORAL_RING = "floral_ring";
    public static final String TYPE_TV_ICON = "tv_icon";
    public static final String TYPE_SINGLE_TEXT = "single_text";
    public static final String TYPE_STATUS_TEXT = "status_text";
    public static final String TYPE_WIFI_ICON = "wifi_icon";
    public static final String TYPE_ACTION_ICONS = "action_icons";
    public static final String TYPE_BANNER = "banner";

    public static final String ID_CENTER_FLORAL_RING = "center_floral_ring";
    public static final String ID_TOP_TV_ICON = "top_tv_icon";
    public static final String ID_TOP_TITLE = "top_title";
    public static final String ID_TOP_SUBTITLE = "top_subtitle";
    public static final String ID_TOP_STATUS = "top_status";
    public static final String ID_TOP_WIFI_ICON = "top_wifi_icon";
    public static final String ID_TOP_ACTION_ICONS = "top_action_icons";
    public static final String ID_BOTTOM_WELCOME_BANNER = "bottom_welcome_banner";
    public static final String ID_BOTTOM_DHIKR_BANNER = "bottom_dhikr_banner";

    private static final Set<String> VALID_TYPES = new HashSet<>();
    private static final Set<String> VALID_FONTS = new HashSet<>();

    static {
        VALID_TYPES.add(TYPE_FLORAL_RING);
        VALID_TYPES.add(TYPE_TV_ICON);
        VALID_TYPES.add(TYPE_SINGLE_TEXT);
        VALID_TYPES.add(TYPE_STATUS_TEXT);
        VALID_TYPES.add(TYPE_WIFI_ICON);
        VALID_TYPES.add(TYPE_ACTION_ICONS);
        VALID_TYPES.add(TYPE_BANNER);

        VALID_FONTS.add(FONT_SANS);
        VALID_FONTS.add(FONT_SERIF);
        VALID_FONTS.add(FONT_MONOSPACE);
    }

    public static class HudElement {
        public final String id;
        public final String type;
        public String label;
        public String text;
        public boolean visible = true;
        public boolean deleted = false;

        public float normX;
        public float normY;
        public float scale = 1.0f;
        public float widthScale = 1.0f;
        public float heightScale = 1.0f;
        public int zOrder = 0;

        public int primaryColor;
        public int secondaryColor;
        public int accentColor;
        public int bgColor;

        public String fontFamily = FONT_SANS;
        public boolean bold = true;
        public boolean italic = false;

        private final RectF lastBounds = new RectF();
        private float ringInnerRadius = 0f;
        private float ringOuterRadius = 0f;
        private float ringCenterX = 0f;
        private float ringCenterY = 0f;

        public HudElement(String id, String type, String label, String text,
                          float normX, float normY, float scale, int zOrder,
                          int primaryColor, int secondaryColor, int accentColor, int bgColor) {
            this.id = id;
            this.type = sanitizeType(type, id);
            this.label = label != null ? label : "عنصر";
            this.text = text != null ? text : "";
            this.normX = sanitizeNorm(normX, 0.5f);
            this.normY = sanitizeNorm(normY, 0.5f);
            this.scale = sanitizeScale(scale, 1.0f);
            this.zOrder = zOrder;
            this.primaryColor = primaryColor;
            this.secondaryColor = secondaryColor;
            this.accentColor = accentColor;
            this.bgColor = bgColor;
        }

        public HudElement copy() {
            HudElement c = new HudElement(
                    id, type, label, text, normX, normY, scale, zOrder,
                    primaryColor, secondaryColor, accentColor, bgColor
            );
            c.widthScale = widthScale;
            c.heightScale = heightScale;
            c.visible = visible;
            c.deleted = deleted;
            c.fontFamily = sanitizeFont(fontFamily);
            c.bold = bold;
            c.italic = italic;
            c.lastBounds.set(lastBounds);
            c.ringInnerRadius = ringInnerRadius;
            c.ringOuterRadius = ringOuterRadius;
            c.ringCenterX = ringCenterX;
            c.ringCenterY = ringCenterY;
            return c;
        }

        public JSONObject toJson() throws JSONException {
            JSONObject obj = new JSONObject();
            obj.put("id", id);
            obj.put("type", sanitizeType(type, id));
            obj.put("label", label);
            obj.put("text", text);
            obj.put("visible", visible);
            obj.put("deleted", deleted);
            obj.put("normX", sanitizeNorm(normX, 0.5f));
            obj.put("normY", sanitizeNorm(normY, 0.5f));
            obj.put("scale", sanitizeScale(scale, 1.0f));
            obj.put("widthScale", clamp(widthScale, 0.45f, 1.8f));
            obj.put("heightScale", clamp(heightScale, 0.45f, 1.8f));
            obj.put("zOrder", zOrder);
            obj.put("primaryColor", primaryColor);
            obj.put("secondaryColor", secondaryColor);
            obj.put("accentColor", accentColor);
            obj.put("bgColor", bgColor);
            obj.put("fontFamily", sanitizeFont(fontFamily));
            obj.put("bold", bold);
            obj.put("italic", italic);
            return obj;
        }

        public static HudElement fromJson(JSONObject obj) {
            String id = obj.optString("id", "");
            if (TextUtils.isEmpty(id)) {
                id = "el_" + UUID.randomUUID().toString().substring(0, 8);
            }
            String rawType = obj.optString("type", inferTypeFromId(id));
            String type = sanitizeType(rawType, id);

            float nx = sanitizeFloatFromJson(obj, "normX", 0.5f, 0.04f, 0.96f);
            float ny = sanitizeFloatFromJson(obj, "normY", 0.5f, 0.04f, 0.96f);
            float sc = sanitizeFloatFromJson(obj, "scale", 1.0f, 0.35f, 2.5f);

            int zVal = obj.optInt("zOrder", 10);
            if (zVal < -500 || zVal > 500) zVal = 10;

            HudElement el = new HudElement(
                    id,
                    type,
                    obj.optString("label", defaultLabelForId(id)),
                    obj.optString("text", ""),
                    nx, ny, sc, zVal,
                    obj.optInt("primaryColor", Color.WHITE),
                    obj.optInt("secondaryColor", Color.parseColor("#F7D774")),
                    obj.optInt("accentColor", Color.parseColor("#D4AF37")),
                    obj.optInt("bgColor", Color.argb(205, 16, 22, 36))
            );
            el.widthScale = sanitizeFloatFromJson(obj, "widthScale", 1.0f, 0.45f, 1.8f);
            el.heightScale = sanitizeFloatFromJson(obj, "heightScale", 1.0f, 0.45f, 1.8f);
            el.visible = obj.optBoolean("visible", true);
            el.deleted = obj.optBoolean("deleted", false);
            el.fontFamily = sanitizeFont(obj.optString("fontFamily", FONT_SANS));
            el.bold = obj.optBoolean("bold", true);
            el.italic = obj.optBoolean("italic", false);
            return el;
        }

        private static float sanitizeFloatFromJson(JSONObject obj, String key, float fallback, float min, float max) {
            double d = obj.optDouble(key, fallback);
            if (Double.isNaN(d) || Double.isInfinite(d)) {
                return fallback;
            }
            float f = (float) d;
            if (Float.isNaN(f) || Float.isInfinite(f)) {
                return fallback;
            }
            return clamp(f, min, max);
        }

        private static float sanitizeNorm(float v, float fallback) {
            if (Float.isNaN(v) || Float.isInfinite(v)) return fallback;
            return clamp(v, 0.04f, 0.96f);
        }

        private static float sanitizeScale(float s, float fallback) {
            if (Float.isNaN(s) || Float.isInfinite(s)) return fallback;
            return clamp(s, 0.35f, 2.5f);
        }

        private static String sanitizeType(String type, String id) {
            if (type != null && VALID_TYPES.contains(type)) {
                return type;
            }
            return inferTypeFromId(id);
        }

        private static String sanitizeFont(String font) {
            if (font != null && VALID_FONTS.contains(font)) {
                return font;
            }
            return FONT_SANS;
        }

        private static String inferTypeFromId(String id) {
            if (ID_CENTER_FLORAL_RING.equals(id)) return TYPE_FLORAL_RING;
            if (ID_TOP_TV_ICON.equals(id)) return TYPE_TV_ICON;
            if (ID_TOP_TITLE.equals(id) || ID_TOP_SUBTITLE.equals(id)) return TYPE_SINGLE_TEXT;
            if (ID_TOP_STATUS.equals(id)) return TYPE_STATUS_TEXT;
            if (ID_TOP_WIFI_ICON.equals(id)) return TYPE_WIFI_ICON;
            if (ID_TOP_ACTION_ICONS.equals(id)) return TYPE_ACTION_ICONS;
            if (ID_BOTTOM_WELCOME_BANNER.equals(id) || ID_BOTTOM_DHIKR_BANNER.equals(id)) return TYPE_BANNER;
            return TYPE_SINGLE_TEXT;
        }

        private static String defaultLabelForId(String id) {
            if (ID_CENTER_FLORAL_RING.equals(id)) return "الإطار الدائري المزخرف";
            if (ID_TOP_TV_ICON.equals(id)) return "أيقونة التلفزيون";
            if (ID_TOP_TITLE.equals(id)) return "العنوان العلوي";
            if (ID_TOP_SUBTITLE.equals(id)) return "نص RECEIVER";
            if (ID_TOP_STATUS.equals(id)) return "حالة الاتصال";
            if (ID_TOP_WIFI_ICON.equals(id)) return "أيقونة الواي فاي";
            if (ID_TOP_ACTION_ICONS.equals(id)) return "أيقونات الإعدادات والاختيار";
            if (ID_BOTTOM_WELCOME_BANNER.equals(id)) return "إطار الترحيب السفلي";
            if (ID_BOTTOM_DHIKR_BANNER.equals(id)) return "إطار الذكر السفلي";
            return "عنصر";
        }

        @Override
        public String toString() {
            String state = deleted ? " [محذوف]" : (!visible ? " [مخفي]" : "");
            return label + " (Z:" + zOrder + ")" + state;
        }
    }

    public interface OnElementChangeListener {
        void onElementSelected(HudElement element);
        void onElementsUpdated();
    }

    private final List<HudElement> elements = new ArrayList<>();
    private final Deque<List<HudElement>> undoStack = new ArrayDeque<>();

    private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint leafPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint petalOuterPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint petalInnerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint haloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint selectionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);

    private final Path tempLeafPath = new Path();
    private final Path tempPetalOuterPath = new Path();
    private final Path tempPetalInnerPath = new Path();
    private final Path tempScrollPath = new Path();
    private final RectF tempRect = new RectF();
    private final RectF tempInnerRect = new RectF();
    private final RectF tempArcRect = new RectF();
    private final List<HudElement> sortedRenderCache = new ArrayList<>();

    private Shader cachedRingShader = null;
    private float cachedShaderCx = Float.NaN;
    private float cachedShaderCy = Float.NaN;
    private float cachedShaderRadius = Float.NaN;
    private int cachedShaderPrimary = 0;
    private int cachedShaderSecondary = 0;

    private final BidiFormatter bidiFormatter = BidiFormatter.getInstance(true);

    private boolean editMode = false;
    private String selectedElementId = null;
    private HudElement draggingElement = null;
    private boolean dragSnapshotRecorded = false;
    private float lastTouchX = 0f;
    private float lastTouchY = 0f;
    private OnElementChangeListener changeListener;

    public OverlayHudRenderer(Context context) {
        super(context);
        init();
    }

    public OverlayHudRenderer(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    public OverlayHudRenderer(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        init();
    }

    private void init() {
        setLayoutDirection(LAYOUT_DIRECTION_RTL);
        setTextDirection(TEXT_DIRECTION_ANY_RTL);

        strokePaint.setStyle(Paint.Style.STROKE);
        strokePaint.setStrokeCap(Paint.Cap.ROUND);
        strokePaint.setStrokeJoin(Paint.Join.ROUND);

        fillPaint.setStyle(Paint.Style.FILL);
        leafPaint.setStyle(Paint.Style.FILL);
        petalOuterPaint.setStyle(Paint.Style.FILL);
        petalInnerPaint.setStyle(Paint.Style.FILL);
        centerPaint.setStyle(Paint.Style.FILL);

        haloPaint.setStyle(Paint.Style.STROKE);

        selectionPaint.setStyle(Paint.Style.STROKE);
        selectionPaint.setColor(Color.parseColor("#00E5FF"));
        selectionPaint.setStrokeWidth(3.5f);
        selectionPaint.setPathEffect(new DashPathEffect(new float[]{14f, 8f}, 0f));

        loadElements();
    }

    private void invalidateRingShaderCache() {
        cachedRingShader = null;
        cachedShaderCx = Float.NaN;
        cachedShaderCy = Float.NaN;
        cachedShaderRadius = Float.NaN;
    }

    private Shader getOrCreateRingShader(float cx, float cy, float radius, int primaryColor, int secondaryColor) {
        if (cachedRingShader != null
                && Math.abs(cx - cachedShaderCx) < 0.5f
                && Math.abs(cy - cachedShaderCy) < 0.5f
                && Math.abs(radius - cachedShaderRadius) < 0.5f
                && primaryColor == cachedShaderPrimary
                && secondaryColor == cachedShaderSecondary) {
            return cachedRingShader;
        }
        cachedShaderCx = cx;
        cachedShaderCy = cy;
        cachedShaderRadius = radius;
        cachedShaderPrimary = primaryColor;
        cachedShaderSecondary = secondaryColor;
        cachedRingShader = new LinearGradient(
                cx - radius, cy - radius, cx + radius, cy + radius,
                new int[]{primaryColor, secondaryColor, Color.parseColor("#8C6216"), primaryColor},
                null, Shader.TileMode.CLAMP
        );
        return cachedRingShader;
    }

    public void setOnElementChangeListener(OnElementChangeListener listener) {
        this.changeListener = listener;
    }

    public void setEditMode(boolean editMode) {
        this.editMode = editMode;
        if (!editMode) {
            draggingElement = null;
            dragSnapshotRecorded = false;
        }
        invalidate();
    }

    public boolean isEditMode() {
        return editMode;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    private void pushUndoSnapshot() {
        List<HudElement> snap = new ArrayList<>(elements.size());
        for (HudElement el : elements) {
            snap.add(el.copy());
        }
        undoStack.push(snap);
        while (undoStack.size() > MAX_UNDO_STEPS) {
            undoStack.removeLast();
        }
    }

    public boolean undoLastChange(boolean saveNow) {
        if (undoStack.isEmpty()) return false;
        List<HudElement> previous = undoStack.pop();
        elements.clear();
        elements.addAll(previous);
        draggingElement = null;
        dragSnapshotRecorded = false;
        if (selectedElementId != null) {
            HudElement sel = findInternalById(selectedElementId);
            if (sel == null || sel.deleted) {
                selectedElementId = null;
                if (changeListener != null) changeListener.onElementSelected(null);
            }
        }
        invalidateRingShaderCache();
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
        return true;
    }

    private HudElement findInternalById(String id) {
        if (id == null) return null;
        for (HudElement el : elements) {
            if (id.equals(el.id)) return el;
        }
        return null;
    }

    public List<HudElement> getAllElements() {
        List<HudElement> copies = new ArrayList<>(elements.size());
        for (HudElement el : elements) {
            copies.add(el.copy());
        }
        return copies;
    }

    public List<HudElement> getActiveElements() {
        List<HudElement> active = new ArrayList<>();
        for (HudElement el : elements) {
            if (!el.deleted) active.add(el.copy());
        }
        return active;
    }

    public List<HudElement> getDeletedElements() {
        List<HudElement> deletedList = new ArrayList<>();
        for (HudElement el : elements) {
            if (el.deleted) deletedList.add(el.copy());
        }
        return deletedList;
    }

    public HudElement getElementById(String id) {
        HudElement found = findInternalById(id);
        return found != null ? found.copy() : null;
    }

    public HudElement getSelectedElement() {
        HudElement sel = findInternalById(selectedElementId);
        if (sel == null || sel.deleted) {
            selectedElementId = null;
            return null;
        }
        return sel.copy();
    }

    public void selectElement(String id) {
        HudElement target = findInternalById(id);
        if (target != null && !target.deleted) {
            this.selectedElementId = target.id;
        } else {
            this.selectedElementId = null;
        }
        invalidate();
        if (changeListener != null) {
            changeListener.onElementSelected(getSelectedElement());
        }
    }

    public HudElement addCustomTextElement(String label, String text, float normX, float normY) {
        return addCustomElement(
                TYPE_SINGLE_TEXT,
                TextUtils.isEmpty(label) ? "نص مخصص" : label,
                text != null ? text : "نص جديد",
                normX, normY, 1.0f,
                Color.WHITE, Color.parseColor("#F7D774"), Color.parseColor("#D4AF37"), Color.TRANSPARENT,
                FONT_SANS, true, false, true
        );
    }

    public HudElement addCustomBannerElement(String label, String text, float normX, float normY) {
        return addCustomElement(
                TYPE_BANNER,
                TextUtils.isEmpty(label) ? "إطار مخصص" : label,
                text != null ? text : "عبارة مخصصة",
                normX, normY, 1.0f,
                Color.WHITE, Color.parseColor("#F7D774"), Color.parseColor("#D4AF37"), Color.argb(205, 16, 22, 36),
                FONT_SANS, true, false, true
        );
    }

    public HudElement addCustomElement(String type, String label, String text,
                                       float normX, float normY, float scale,
                                       int primaryColor, int secondaryColor, int accentColor, int bgColor,
                                       String fontFamily, boolean bold, boolean italic,
                                       boolean saveNow) {
        pushUndoSnapshot();
        int nextZ = 40;
        for (HudElement el : elements) {
            if (el.zOrder >= nextZ) nextZ = el.zOrder + 1;
        }
        String id = "custom_" + UUID.randomUUID().toString().substring(0, 8);
        HudElement created = new HudElement(
                id, type, label, text,
                HudElement.sanitizeNorm(normX, 0.5f),
                HudElement.sanitizeNorm(normY, 0.5f),
                HudElement.sanitizeScale(scale, 1.0f),
                nextZ,
                primaryColor, secondaryColor, accentColor, bgColor
        );
        created.fontFamily = HudElement.sanitizeFont(fontFamily);
        created.bold = bold;
        created.italic = italic;

        elements.add(created);
        normalizeZOrderInternal();
        selectedElementId = created.id;
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
        if (changeListener != null) changeListener.onElementSelected(created.copy());
        return created.copy();
    }

    public boolean restoreElement(String id, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || !el.deleted) return false;
        pushUndoSnapshot();
        el.deleted = false;
        el.visible = true;
        selectedElementId = el.id;
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
        if (changeListener != null) changeListener.onElementSelected(el.copy());
        return true;
    }

    public void restoreAllDeletedElements(boolean saveNow) {
        boolean anyDeleted = false;
        for (HudElement el : elements) {
            if (el.deleted) {
                anyDeleted = true;
                break;
            }
        }
        if (!anyDeleted) return;
        pushUndoSnapshot();
        for (HudElement el : elements) {
            if (el.deleted) {
                el.deleted = false;
                el.visible = true;
            }
        }
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void setElementVisible(String id, boolean visible, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted || el.visible == visible) return;
        pushUndoSnapshot();
        el.visible = visible;
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void setElementDeleted(String id, boolean deleted, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted == deleted) return;
        pushUndoSnapshot();
        el.deleted = deleted;
        if (!deleted) {
            el.visible = true;
        } else if (id.equals(selectedElementId)) {
            selectedElementId = null;
            if (changeListener != null) changeListener.onElementSelected(null);
        }
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void updateElementText(String id, String text, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted) return;
        String safeText = text != null ? text : "";
        if (safeText.equals(el.text)) return;
        pushUndoSnapshot();
        el.text = safeText;
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void updateElementLabel(String id, String label, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted || TextUtils.isEmpty(label)) return;
        String trimmed = label.trim();
        if (trimmed.equals(el.label)) return;
        pushUndoSnapshot();
        el.label = trimmed;
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void updateElementPosition(String id, float normX, float normY, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted) return;
        float nx = HudElement.sanitizeNorm(normX, el.normX);
        float ny = HudElement.sanitizeNorm(normY, el.normY);
        if (Math.abs(nx - el.normX) < 0.0001f && Math.abs(ny - el.normY) < 0.0001f) return;
        pushUndoSnapshot();
        el.normX = nx;
        el.normY = ny;
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void updateElementScale(String id, float scale, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted) return;
        float s = HudElement.sanitizeScale(scale, el.scale);
        if (Math.abs(s - el.scale) < 0.0001f) return;
        pushUndoSnapshot();
        el.scale = s;
        if (TYPE_FLORAL_RING.equals(el.type)) invalidateRingShaderCache();
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void updateElementFrameSize(String id, float widthScale, float heightScale, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted) return;
        float nw = clamp(widthScale, 0.45f, 1.8f);
        float nh = clamp(heightScale, 0.45f, 1.8f);
        if (Math.abs(nw - el.widthScale) < 0.0001f && Math.abs(nh - el.heightScale) < 0.0001f) return;
        pushUndoSnapshot(); el.widthScale = nw; el.heightScale = nh;
        invalidateRingShaderCache(); invalidate();
        if (saveNow) saveElements(); notifyUpdated();
    }

    public void updateElementColors(String id, int primaryColor, int secondaryColor,
                                  int accentColor, int bgColor, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted) return;
        if (el.primaryColor == primaryColor
                && el.secondaryColor == secondaryColor
                && el.accentColor == accentColor
                && el.bgColor == bgColor) {
            return;
        }
        pushUndoSnapshot();
        el.primaryColor = primaryColor;
        el.secondaryColor = secondaryColor;
        el.accentColor = accentColor;
        el.bgColor = bgColor;
        if (TYPE_FLORAL_RING.equals(el.type)) invalidateRingShaderCache();
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void updateElementTypography(String id, String fontFamily, boolean bold, boolean italic, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted) return;
        String fam = HudElement.sanitizeFont(fontFamily);
        if (fam.equals(el.fontFamily) && el.bold == bold && el.italic == italic) return;
        pushUndoSnapshot();
        el.fontFamily = fam;
        el.bold = bold;
        el.italic = italic;
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    // إعادة تنظيم zOrder بشكل متسلسل لتفادي التعارض والفجوات
    public void normalizeZOrder(boolean saveNow) {
        pushUndoSnapshot();
        normalizeZOrderInternal();
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    private void normalizeZOrderInternal() {
        List<HudElement> ordered = new ArrayList<>(elements);
        Collections.sort(ordered, new Comparator<HudElement>() {
            @Override
            public int compare(HudElement a, HudElement b) {
                int cmp = Integer.compare(a.zOrder, b.zOrder);
                if (cmp != 0) return cmp;
                return a.id.compareTo(b.id);
            }
        });
        int z = 10;
        for (HudElement el : ordered) {
            el.zOrder = z;
            z += 1;
        }
    }

    public void moveElementLayer(String id, int deltaZ, boolean saveNow) {
        HudElement el = findInternalById(id);
        if (el == null || el.deleted || deltaZ == 0) return;
        pushUndoSnapshot();
        normalizeZOrderInternal();
        List<HudElement> ordered = new ArrayList<>(elements);
        Collections.sort(ordered, new Comparator<HudElement>() {
            @Override
            public int compare(HudElement a, HudElement b) {
                return Integer.compare(a.zOrder, b.zOrder);
            }
        });
        int currentIndex = ordered.indexOf(el);
        int targetIndex = clampInt(currentIndex + (deltaZ > 0 ? 1 : -1), 0, ordered.size() - 1);
        if (currentIndex != targetIndex && currentIndex >= 0) {
            HudElement other = ordered.get(targetIndex);
            int tmp = el.zOrder;
            el.zOrder = other.zOrder;
            other.zOrder = tmp;
        }
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void bringElementToFront(String id, boolean saveNow) {
        HudElement target = findInternalById(id);
        if (target == null || target.deleted) return;
        pushUndoSnapshot();
        normalizeZOrderInternal();
        int maxZ = target.zOrder;
        for (HudElement el : elements) {
            if (el.zOrder > maxZ) maxZ = el.zOrder;
        }
        if (target.zOrder < maxZ) {
            target.zOrder = maxZ + 1;
            normalizeZOrderInternal();
        }
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void sendElementToBack(String id, boolean saveNow) {
        HudElement target = findInternalById(id);
        if (target == null || target.deleted) return;
        pushUndoSnapshot();
        normalizeZOrderInternal();
        int minZ = target.zOrder;
        for (HudElement el : elements) {
            if (el.zOrder < minZ) minZ = el.zOrder;
        }
        if (target.zOrder > minZ) {
            target.zOrder = minZ - 1;
            normalizeZOrderInternal();
        }
        invalidate();
        if (saveNow) saveElements();
        notifyUpdated();
    }

    public void resetToDefaults(boolean saveNow) {
        if (saveNow && !elements.isEmpty()) {
            pushUndoSnapshot();
        }
        elements.clear();
        int goldBright = Color.parseColor("#FFF2B2");
        int goldMid = Color.parseColor("#D4AF37");
        int rosePink = Color.parseColor("#D4AF37");
        int darkBanner = Color.argb(205, 16, 22, 36);

        elements.add(new HudElement(
                ID_CENTER_FLORAL_RING, TYPE_FLORAL_RING,
                "الإطار الدائري المزخرف", "",
                0.50f, 0.46f, 1.0f, 10,
                goldBright, goldMid, rosePink, Color.TRANSPARENT
        ));
        elements.add(new HudElement(
                ID_TOP_TV_ICON, TYPE_TV_ICON,
                "أيقونة التلفزيون", "",
                0.08f, 0.08f, 1.0f, 11,
                Color.WHITE, goldMid, goldBright, Color.TRANSPARENT
        ));
        elements.add(new HudElement(
                ID_TOP_TITLE, TYPE_SINGLE_TEXT,
                "العنوان العلوي", "Abo Ezzat",
                0.18f, 0.065f, 1.0f, 12,
                Color.WHITE, goldMid, goldBright, Color.TRANSPARENT
        ));
        elements.add(new HudElement(
                ID_TOP_SUBTITLE, TYPE_SINGLE_TEXT,
                "نص RECEIVER", "RECEIVER",
                0.18f, 0.115f, 1.0f, 13,
                Color.parseColor("#FFE196"), goldMid, goldBright, Color.TRANSPARENT
        ));
        elements.add(new HudElement(
                ID_TOP_STATUS, TYPE_STATUS_TEXT,
                "حالة الاتصال", "جاهز يا معلم\nفي انتظار الرابط من جهازك",
                0.81f, 0.085f, 1.0f, 14,
                Color.WHITE, goldMid, goldBright, Color.TRANSPARENT
        ));
        elements.add(new HudElement(
                ID_TOP_WIFI_ICON, TYPE_WIFI_ICON,
                "أيقونة الواي فاي", "",
                0.65f, 0.085f, 1.0f, 15,
                Color.WHITE, goldBright, goldMid, Color.TRANSPARENT
        ));
        elements.add(new HudElement(
                ID_TOP_ACTION_ICONS, TYPE_ACTION_ICONS,
                "أيقونات الإعدادات والاختيار", "",
                0.93f, 0.075f, 1.0f, 16,
                goldBright, goldMid, Color.WHITE, Color.TRANSPARENT
        ));
        elements.add(new HudElement(
                ID_BOTTOM_WELCOME_BANNER, TYPE_BANNER,
                "إطار الترحيب السفلي", "أهلاً بك يا أبو عزت",
                0.50f, 0.78f, 1.0f, 17,
                Color.WHITE, goldBright, goldMid, darkBanner
        ));
        elements.add(new HudElement(
                ID_BOTTOM_DHIKR_BANNER, TYPE_BANNER,
                "إطار الذكر السفلي", "سبحان الله وبحمده سبحان الله العظيم",
                0.50f, 0.90f, 1.0f, 18,
                Color.parseColor("#FFF4D2"), goldBright, goldMid, darkBanner
        ));

        selectedElementId = null;
        invalidateRingShaderCache();
        invalidate();
        if (saveNow) {
            saveElements();
        }
        notifyUpdated();
    }

    public void saveElements() {
        try {
            JSONArray arr = new JSONArray();
            for (HudElement el : elements) {
                arr.put(el.toJson());
            }
            SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            prefs.edit().putString(KEY_ELEMENTS_JSON, arr.toString()).apply();
        } catch (JSONException ignored) {
        }
    }

    public void loadElements() {
        elements.clear();
        undoStack.clear();
        SharedPreferences prefs = getContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_ELEMENTS_JSON, null);

        // ترحيل تلقائي وآمن من hud_elements_v2 إلى hud_elements_v3
        if ((raw == null || raw.trim().isEmpty()) && prefs.contains(KEY_ELEMENTS_V2)) {
            String legacyRaw = prefs.getString(KEY_ELEMENTS_V2, null);
            if (legacyRaw != null && !legacyRaw.trim().isEmpty()) {
                raw = legacyRaw;
                prefs.edit().putString(KEY_ELEMENTS_JSON, legacyRaw).apply();
            }
        }

        if (raw == null || raw.trim().isEmpty()) {
            resetToDefaults(false);
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj != null) {
                    elements.add(HudElement.fromJson(obj));
                }
            }
            if (elements.isEmpty()) {
                resetToDefaults(false);
            }
        } catch (JSONException e) {
            resetToDefaults(false);
        }
        invalidateRingShaderCache();
        invalidate();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw || h != oldh) {
            invalidateRingShaderCache();
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!editMode) {
            return super.onTouchEvent(event);
        }
        float x = event.getX();
        float y = event.getY();
        int w = Math.max(1, getWidth());
        int h = Math.max(1, getHeight());

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                HudElement hit = findBestHitElement(x, y);
                if (hit != null && !hit.deleted) {
                    selectedElementId = hit.id;
                    draggingElement = hit;
                    dragSnapshotRecorded = false;
                    lastTouchX = x;
                    lastTouchY = y;
                    invalidate();
                    if (changeListener != null) {
                        changeListener.onElementSelected(hit.copy());
                    }
                    return true;
                }
                return false;

            case MotionEvent.ACTION_MOVE:
                if (draggingElement != null && !draggingElement.deleted) {
                    float dx = (x - lastTouchX) / w;
                    float dy = (y - lastTouchY) / h;
                    if (Math.abs(dx) > 0.0005f || Math.abs(dy) > 0.0005f) {
                        if (!dragSnapshotRecorded) {
                            pushUndoSnapshot();
                            dragSnapshotRecorded = true;
                        }
                        draggingElement.normX = HudElement.sanitizeNorm(draggingElement.normX + dx, draggingElement.normX);
                        draggingElement.normY = HudElement.sanitizeNorm(draggingElement.normY + dy, draggingElement.normY);
                        lastTouchX = x;
                        lastTouchY = y;
                        invalidate();
                        notifyUpdated();
                    }
                    return true;
                }
                return false;

            case MotionEvent.ACTION_UP:
                boolean wasDraggingUp = draggingElement != null;
                boolean changedUp = dragSnapshotRecorded;
                draggingElement = null;
                dragSnapshotRecorded = false;
                if (wasDraggingUp && changedUp) {
                    saveElements();
                }
                return wasDraggingUp;

            case MotionEvent.ACTION_CANCEL:
                boolean wasDraggingCancel = draggingElement != null;
                boolean changedCancel = dragSnapshotRecorded;
                draggingElement = null;
                dragSnapshotRecorded = false;
                if (wasDraggingCancel && changedCancel) {
                    // عدم حفظ سحب غير مكتمل أُلغي بـ ACTION_CANCEL
                    undoLastChange(false);
                }
                return wasDraggingCancel;
        }
        return super.onTouchEvent(event);
    }
    private HudElement findBestHitElement(float x, float y) {
        rebuildSortedCache();
        for (int i = sortedRenderCache.size() - 1; i >= 0; i--) {
            HudElement el = sortedRenderCache.get(i);
            if (TYPE_FLORAL_RING.equals(el.type)) {
                if (isPointOnRingBand(el, x, y)) return el;
                continue;
            }
            if (!el.lastBounds.isEmpty() && el.lastBounds.contains(x, y)) {
                return el;
            }
        }
        return null;
    }

    private boolean isPointOnRingBand(HudElement el, float x, float y) {
        if (el.ringOuterRadius <= 0f) return false;
        float dx = (x - el.ringCenterX) / Math.max(0.01f, el.widthScale);
        float dy = (y - el.ringCenterY) / Math.max(0.01f, el.heightScale);
        float dist = (float) Math.hypot(dx, dy);
        return dist >= el.ringInnerRadius && dist <= el.ringOuterRadius;
    }

    private void rebuildSortedCache() {
        sortedRenderCache.clear();
        for (HudElement el : elements) {
            if (!el.deleted && el.visible) {
                sortedRenderCache.add(el);
            }
        }
        Collections.sort(sortedRenderCache, new Comparator<HudElement>() {
            @Override
            public int compare(HudElement a, HudElement b) {
                int cmp = Integer.compare(a.zOrder, b.zOrder);
                if (cmp != 0) return cmp;
                return a.id.compareTo(b.id);
            }
        });
    }

    // ضبط موضع الرسم الفعلي وحدود العنصر داخل مساحة التصميم
    private void clampBoundsToViewport(HudElement el, float[] centerXY, int w, int h) {
        if (el.lastBounds.isEmpty()) return;
        float margin = 8f;
        float shiftX = 0f;
        float shiftY = 0f;

        if (el.lastBounds.left < margin) {
            shiftX = margin - el.lastBounds.left;
        } else if (el.lastBounds.right > w - margin) {
            shiftX = (w - margin) - el.lastBounds.right;
        }

        if (el.lastBounds.top < margin) {
            shiftY = margin - el.lastBounds.top;
        } else if (el.lastBounds.bottom > h - margin) {
            shiftY = (h - margin) - el.lastBounds.bottom;
        }

        if (shiftX != 0f || shiftY != 0f) {
            centerXY[0] += shiftX;
            centerXY[1] += shiftY;
            el.lastBounds.offset(shiftX, shiftY);
            centerXY[0] = clamp(centerXY[0], margin + (el.lastBounds.width() * 0.5f),
                    w - margin - (el.lastBounds.width() * 0.5f));
            centerXY[1] = clamp(centerXY[1], margin + (el.lastBounds.height() * 0.5f),
                    h - margin - (el.lastBounds.height() * 0.5f));
            el.normX = HudElement.sanitizeNorm(centerXY[0] / Math.max(1f, w), el.normX);
            el.normY = HudElement.sanitizeNorm(centerXY[1] / Math.max(1f, h), el.normY);
            if (TYPE_FLORAL_RING.equals(el.type)) {
                el.ringCenterX += shiftX;
                el.ringCenterY += shiftY;
            }
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        for (HudElement el : elements) {
            el.lastBounds.setEmpty();
            el.ringInnerRadius = 0f;
            el.ringOuterRadius = 0f;
        }

        float minDim = Math.min(w, h);
        float baseScale = clamp(minDim / 720f, 0.55f, 1.85f);
        float safePadX = Math.max(16f, w * 0.03f);
        float safePadY = Math.max(16f, h * 0.035f);

        rebuildSortedCache();
        float[] centerXY = new float[2];

        for (HudElement el : sortedRenderCache) {
            float effScale = HudElement.sanitizeScale(baseScale * el.scale, 1.0f);
            centerXY[0] = clamp(HudElement.sanitizeNorm(el.normX, 0.5f) * w, safePadX, w - safePadX);
            centerXY[1] = clamp(HudElement.sanitizeNorm(el.normY, 0.5f) * h, safePadY, h - safePadY);

            // حساب الحدود أولاً لضمان رسم العنصر في الموضع المضبوط فعلياً
            computeElementBounds(el, centerXY[0], centerXY[1], w, h, minDim, safePadX, effScale);
            clampBoundsToViewport(el, centerXY, w, h);

            float drawCx = centerXY[0];
            float drawCy = centerXY[1];

            switch (el.type) {
                case TYPE_FLORAL_RING:
                    drawCenterFloralRing(canvas, el, drawCx, drawCy, minDim, effScale);
                    break;
                case TYPE_TV_ICON:
                    drawTopTvIcon(canvas, el, drawCx, drawCy, effScale);
                    break;
                case TYPE_STATUS_TEXT:
                    drawMultiLineStatus(canvas, el, drawCx, drawCy, w, 20f * effScale, effScale);
                    break;
                case TYPE_WIFI_ICON:
                    drawWifiIcon(canvas, el, drawCx, drawCy, effScale);
                    break;
                case TYPE_ACTION_ICONS:
                    drawTopActionIcons(canvas, el, drawCx, drawCy, effScale);
                    break;
                case TYPE_BANNER:
                    float bannerW = Math.min(w - (safePadX * 2f), w * 0.64f) * el.widthScale;
                    drawOrnamentalBanner(canvas, el, drawCx, drawCy, bannerW, 64f * effScale * el.heightScale, 30f * effScale, effScale);
                    break;
                case TYPE_SINGLE_TEXT:
                default:
                    float size = ID_TOP_SUBTITLE.equals(el.id) ? 18f * effScale : 26f * effScale;
                    drawSingleLineText(canvas, el, drawCx, drawCy, w - (safePadX * 2f), size, effScale);
                    break;
            }

            if (editMode && el.id.equals(selectedElementId) && !el.lastBounds.isEmpty()) {
                tempRect.set(el.lastBounds);
                tempRect.inset(-4f, -4f);
                canvas.drawRoundRect(tempRect, 10f, 10f, selectionPaint);
            }
        }
    }

    private void computeElementBounds(HudElement el, float cx, float cy, int w, int h,
                                      float minDim, float safePadX, float scale) {
        switch (el.type) {
            case TYPE_FLORAL_RING: {
                float radius = Math.min(minDim * 0.29f, 220f * scale);
                float pad = 32f * scale;
                float rx = (radius + pad) * el.widthScale;
                float ry = (radius + pad) * el.heightScale;
                el.ringCenterX = cx;
                el.ringCenterY = cy;
                el.ringInnerRadius = Math.max(0f, radius - pad);
                el.ringOuterRadius = radius + pad;
                el.lastBounds.set(cx - rx, cy - ry, cx + rx, cy + ry);
                break;
            }
            case TYPE_TV_ICON: {
                float tvW = 52f * scale;
                float tvH = 36f * scale;
                float tvLeft = cx - tvW * 0.5f;
                float tvTop = cy - tvH * 0.5f;
                el.lastBounds.set(tvLeft - 8f * scale, tvTop - 14f * scale, tvLeft + tvW + 8f * scale, tvTop + tvH + 8f * scale);
                break;
            }
            case TYPE_STATUS_TEXT: {
                float textSize = 20f * scale;
                configureTextPaint(el, textSize, scale);
                String formatted = formatArabicBidi(el.text);
                int maxW = Math.max(120, (int) Math.min(w * 0.42f, 360f * scale));
                StaticLayout layout = buildStaticLayout(formatted, textPaint, maxW, Layout.Alignment.ALIGN_NORMAL, TextDirectionHeuristics.RTL);
                float left = cx - maxW * 0.5f;
                float top = cy - layout.getHeight() * 0.5f;
                el.lastBounds.set(left - 6f * scale, top - 4f * scale, left + maxW + 6f * scale, top + layout.getHeight() + 4f * scale);
                break;
            }
            case TYPE_WIFI_ICON: {
                float r = 18f * scale;
                el.lastBounds.set(cx - r - 6f, cy - r - 6f, cx + r + 6f, cy + r + 6f);
                break;
            }
            case TYPE_ACTION_ICONS: {
                float btnR = 19f * scale;
                float gearCx = cx + btnR + 6f * scale;
                float circleCx = cx - btnR - 6f * scale;
                el.lastBounds.set(circleCx - btnR - 6f, cy - btnR - 6f, gearCx + btnR + 6f, cy + btnR + 6f);
                break;
            }
            case TYPE_BANNER: {
                float boxW = Math.min(w - (safePadX * 2f), w * 0.64f) * el.widthScale;
                float boxH = 64f * scale * el.heightScale;
                float left = cx - boxW * 0.5f;
                float right = cx + boxW * 0.5f;
                float top = cy - boxH * 0.5f;
                float bottom = cy + boxH * 0.5f;
                el.lastBounds.set(left - 30f * scale, top - 14f * scale, right + 30f * scale, bottom + 14f * scale);
                break;
            }
            case TYPE_SINGLE_TEXT:
            default: {
                float textSize = ID_TOP_SUBTITLE.equals(el.id) ? 18f * scale : 26f * scale;
                float maxAllowedWidth = w - (safePadX * 2f);
                configureTextPaint(el, textSize, scale);
                String formatted = formatArabicBidi(el.text);
                int width = Math.max(60, (int) Math.min(maxAllowedWidth, Math.max(120f * scale, textPaint.measureText(formatted) + 24f * scale)));
                StaticLayout layout = buildStaticLayout(formatted, textPaint, width, Layout.Alignment.ALIGN_CENTER, TextDirectionHeuristics.FIRSTSTRONG_RTL);
                float left = cx - width * 0.5f;
                float top = cy - layout.getHeight() * 0.5f;
                el.lastBounds.set(left - 6f * scale, top - 4f * scale, left + width + 6f * scale, top + layout.getHeight() + 4f * scale);
                break;
            }
        }
    }

    private void drawCenterFloralRing(Canvas canvas, HudElement el, float cx, float cy, float minDim, float scale) {
        float radius = Math.min(minDim * 0.29f, 220f * scale);
        canvas.save(); canvas.scale(el.widthScale, el.heightScale, cx, cy);

        haloPaint.setColor(Color.argb(45, Color.red(el.secondaryColor), Color.green(el.secondaryColor), Color.blue(el.secondaryColor)));
        haloPaint.setStrokeWidth(Math.max(8f, 14f * scale));
        canvas.drawCircle(cx, cy, radius + 4f * scale, haloPaint);

        strokePaint.setShader(getOrCreateRingShader(cx, cy, radius, el.primaryColor, el.secondaryColor));
        strokePaint.setStrokeWidth(Math.max(3f, 6f * scale));
        canvas.drawCircle(cx, cy, radius, strokePaint);

        strokePaint.setStrokeWidth(Math.max(1.8f, 2.6f * scale));
        canvas.drawCircle(cx, cy, radius - 10f * scale, strokePaint);
        strokePaint.setShader(null);

        leafPaint.setColor(el.accentColor);
        petalOuterPaint.setColor(el.secondaryColor);
        petalInnerPaint.setColor(Color.WHITE);
        centerPaint.setColor(el.primaryColor);

        int flowerCount = 12;
        for (int i = 0; i < flowerCount; i++) {
            double rad = Math.toRadians(i * (360.0 / flowerCount) - 90.0);
            float fx = cx + (float) (Math.cos(rad) * radius);
            float fy = cy + (float) (Math.sin(rad) * radius);
            float deg = (float) Math.toDegrees(rad);

            drawLeaf(canvas, fx, fy, deg + 35f, 22f * scale);
            drawLeaf(canvas, fx, fy, deg - 35f, 22f * scale);
            drawRoseFlower(canvas, fx, fy, 14f * scale);
            drawIslamicStar(canvas, fx, fy, 7.5f * scale, el.accentColor);
        }
        canvas.restore();
    }

    private void drawIslamicStar(Canvas canvas, float cx, float cy, float radius, int color) {
        canvas.save(); canvas.translate(cx, cy);
        strokePaint.setColor(color); strokePaint.setStrokeWidth(Math.max(1f, 1.4f * radius / 8f));
        strokePaint.setStyle(Paint.Style.STROKE);
        for (int i = 0; i < 2; i++) { canvas.save(); canvas.rotate(i * 45f);
            Path star = new Path(); star.moveTo(0f, -radius);
            star.lineTo(radius * .34f, -radius * .34f); star.lineTo(radius, 0f);
            star.lineTo(radius * .34f, radius * .34f); star.lineTo(0f, radius);
            star.lineTo(-radius * .34f, radius * .34f); star.lineTo(-radius, 0f);
            star.lineTo(-radius * .34f, -radius * .34f); star.close();
            canvas.drawPath(star, strokePaint); canvas.restore();
        } canvas.restore();
    }

    private void drawLeaf(Canvas canvas, float x, float y, float deg, float size) {
        canvas.save();
        canvas.translate(x, y);
        canvas.rotate(deg);
        tempLeafPath.reset();
        tempLeafPath.moveTo(0f, 0f);
        tempLeafPath.quadTo(size * 0.65f, -size * 0.45f, size * 1.3f, 0f);
        tempLeafPath.quadTo(size * 0.65f, size * 0.45f, 0f, 0f);
        tempLeafPath.close();
        canvas.drawPath(tempLeafPath, leafPaint);
        canvas.restore();
    }

    private void drawRoseFlower(Canvas canvas, float cx, float cy, float r) {
        canvas.save();
        canvas.translate(cx, cy);
        for (int i = 0; i < 6; i++) {
            canvas.save();
            canvas.rotate(i * 60f);

            tempPetalOuterPath.reset();
            tempPetalOuterPath.moveTo(0f, 0f);
            tempPetalOuterPath.cubicTo(-r * 0.85f, -r * 0.45f, -r * 0.7f, -r * 1.25f, 0f, -r * 1.1f);
            tempPetalOuterPath.cubicTo(r * 0.7f, -r * 1.25f, r * 0.85f, -r * 0.45f, 0f, 0f);
            canvas.drawPath(tempPetalOuterPath, petalOuterPaint);

            tempPetalInnerPath.reset();
            tempPetalInnerPath.moveTo(0f, -r * 0.15f);
            tempPetalInnerPath.cubicTo(-r * 0.45f, -r * 0.4f, -r * 0.35f, -r * 0.85f, 0f, -r * 0.75f);
            tempPetalInnerPath.cubicTo(r * 0.35f, -r * 0.85f, r * 0.45f, -r * 0.4f, 0f, -r * 0.15f);
            canvas.drawPath(tempPetalInnerPath, petalInnerPaint);

            canvas.restore();
        }
        canvas.drawCircle(0f, 0f, r * 0.28f, centerPaint);
        canvas.restore();
    }

    private void drawTopTvIcon(Canvas canvas, HudElement el, float cx, float cy, float scale) {
        float tvW = 52f * scale;
        float tvH = 36f * scale;
        float tvLeft = cx - tvW * 0.5f;
        float tvTop = cy - tvH * 0.5f;

        strokePaint.setColor(el.primaryColor);
        strokePaint.setStrokeWidth(Math.max(2.4f, 3.2f * scale));
        tempRect.set(tvLeft, tvTop, tvLeft + tvW, tvTop + tvH);
        canvas.drawRoundRect(tempRect, 6f * scale, 6f * scale, strokePaint);
        canvas.drawLine(tvLeft + tvW * 0.5f, tvTop, tvLeft + tvW * 0.22f, tvTop - 11f * scale, strokePaint);
        canvas.drawLine(tvLeft + tvW * 0.5f, tvTop, tvLeft + tvW * 0.78f, tvTop - 11f * scale, strokePaint);
    }

    private void drawSingleLineText(Canvas canvas, HudElement el, float cx, float cy,
                                    float maxAllowedWidth, float textSize, float scale) {
        configureTextPaint(el, textSize, scale);
        String formatted = formatArabicBidi(el.text);
        int width = Math.max(60, (int) Math.min(maxAllowedWidth, Math.max(120f * scale, textPaint.measureText(formatted) + 24f * scale)));
        StaticLayout layout = buildStaticLayout(formatted, textPaint, width, Layout.Alignment.ALIGN_CENTER, TextDirectionHeuristics.FIRSTSTRONG_RTL);

        float left = cx - width * 0.5f;
        float top = cy - layout.getHeight() * 0.5f;
        canvas.save();
        canvas.translate(left, top);
        layout.draw(canvas);
        canvas.restore();
    }

    private void drawMultiLineStatus(Canvas canvas, HudElement el, float cx, float cy,
                                      int screenWidth, float textSize, float scale) {
        configureTextPaint(el, textSize, scale);
        String formatted = formatArabicBidi(el.text);
        int maxW = Math.max(120, (int) Math.min(screenWidth * 0.42f, 360f * scale));
        StaticLayout layout = buildStaticLayout(formatted, textPaint, maxW, Layout.Alignment.ALIGN_NORMAL, TextDirectionHeuristics.RTL);

        float left = cx - maxW * 0.5f;
        float top = cy - layout.getHeight() * 0.5f;
        canvas.save();
        canvas.translate(left, top);
        layout.draw(canvas);
        canvas.restore();
    }

    private void drawWifiIcon(Canvas canvas, HudElement el, float cx, float cy, float scale) {
        float r = 18f * scale;
        fillPaint.setColor(el.secondaryColor);
        canvas.drawCircle(cx, cy + r * 0.45f, r * 0.14f, fillPaint);

        strokePaint.setColor(el.primaryColor);
        strokePaint.setStrokeWidth(Math.max(2.2f, 3f * scale));
        for (int i = 1; i <= 3; i++) {
            float arcR = r * 0.35f * i;
            tempArcRect.set(cx - arcR, cy + r * 0.45f - arcR, cx + arcR, cy + r * 0.45f + arcR);
            canvas.drawArc(tempArcRect, -135f, 90f, false, strokePaint);
        }
    }

    private void drawTopActionIcons(Canvas canvas, HudElement el, float cx, float cy, float scale) {
        float btnR = 19f * scale;
        float gearCx = cx + btnR + 6f * scale;
        float circleCx = cx - btnR - 6f * scale;

        fillPaint.setColor(el.secondaryColor);
        strokePaint.setColor(el.primaryColor);
        strokePaint.setStrokeWidth(Math.max(2f, 2.5f * scale));

        canvas.drawCircle(circleCx, cy, btnR, fillPaint);
        canvas.drawCircle(circleCx, cy, btnR, strokePaint);

        canvas.drawCircle(gearCx, cy, btnR, fillPaint);
        canvas.drawCircle(gearCx, cy, btnR, strokePaint);

        strokePaint.setColor(el.accentColor);
        float innerR = btnR * 0.34f;
        canvas.drawCircle(gearCx, cy, innerR, strokePaint);
        for (int i = 0; i < 8; i++) {
            double a = Math.toRadians(i * 45.0);
            float x1 = gearCx + (float) (Math.cos(a) * (innerR + 2f * scale));
            float y1 = cy + (float) (Math.sin(a) * (innerR + 2f * scale));
            float x2 = gearCx + (float) (Math.cos(a) * (btnR * 0.68f));
            float y2 = cy + (float) (Math.sin(a) * (btnR * 0.68f));
            canvas.drawLine(x1, y1, x2, y2, strokePaint);
        }
    }

    private void drawOrnamentalBanner(Canvas canvas, HudElement el, float cx, float cy,
                                      float boxW, float boxH, float textSize, float scale) {
        float left = cx - boxW * 0.5f;
        float right = cx + boxW * 0.5f;
        float top = cy - boxH * 0.5f;
        float bottom = cy + boxH * 0.5f;
        float cornerR = boxH * 0.34f;

        fillPaint.setColor(el.bgColor);
        tempRect.set(left, top, right, bottom);
        canvas.drawRoundRect(tempRect, cornerR, cornerR, fillPaint);

        strokePaint.setColor(el.secondaryColor);
        strokePaint.setStrokeWidth(Math.max(2.5f, 3.8f * scale));
        canvas.drawRoundRect(tempRect, cornerR, cornerR, strokePaint);

        strokePaint.setColor(el.primaryColor);
        strokePaint.setStrokeWidth(Math.max(1.5f, 2f * scale));
        tempInnerRect.set(left + 5f * scale, top + 5f * scale, right - 5f * scale, bottom - 5f * scale);
        canvas.drawRoundRect(tempInnerRect, cornerR * 0.8f, cornerR * 0.8f, strokePaint);

        drawSideScroll(canvas, el, left, cy, -1f, scale);
        drawSideScroll(canvas, el, right, cy, 1f, scale);

        // Interlaced botanical vine and eight-point Islamic geometry along both rails.
        leafPaint.setColor(el.accentColor);
        float vineStep = Math.max(22f * scale, 30f * scale);
        for (float x = left + 30f * scale; x < right - 24f * scale; x += vineStep) {
            drawLeaf(canvas, x, top + 3f * scale, 35f, 7f * scale);
            drawLeaf(canvas, x, top + 3f * scale, 145f, 7f * scale);
            drawLeaf(canvas, x, bottom - 3f * scale, -35f, 7f * scale);
            drawLeaf(canvas, x, bottom - 3f * scale, -145f, 7f * scale);
            drawIslamicStar(canvas, x, top + 3f * scale, 4f * scale, el.secondaryColor);
            drawIslamicStar(canvas, x, bottom - 3f * scale, 4f * scale, el.secondaryColor);
        }

        configureTextPaint(el, textSize, scale);
        String formatted = formatArabicBidi(el.text);
        int textWidth = Math.max(40, (int) (boxW - 36f * scale));
        StaticLayout layout = buildStaticLayout(formatted, textPaint, textWidth, Layout.Alignment.ALIGN_CENTER, TextDirectionHeuristics.FIRSTSTRONG_RTL);

        canvas.save();
        canvas.translate(left + 18f * scale, top + (boxH - layout.getHeight()) * 0.5f);
        layout.draw(canvas);
        canvas.restore();
    }

    private void drawSideScroll(Canvas canvas, HudElement el, float edgeX, float cy, float dir, float scale) {
        canvas.save();
        canvas.translate(edgeX, cy);
        canvas.scale(dir, 1f);

        strokePaint.setColor(el.accentColor);
        strokePaint.setStrokeWidth(Math.max(2.2f, 3f * scale));
        tempScrollPath.reset();
        tempScrollPath.moveTo(0f, -11f * scale);
        tempScrollPath.cubicTo(17f * scale, -20f * scale, 26f * scale, -4f * scale, 13f * scale, 2f * scale);
        tempScrollPath.cubicTo(26f * scale, 8f * scale, 17f * scale, 22f * scale, 0f, 11f * scale);
        canvas.drawPath(tempScrollPath, strokePaint);

        fillPaint.setColor(el.primaryColor);
        canvas.drawCircle(15f * scale, 0f, 4f * scale, fillPaint);
        canvas.restore();
    }

    private String formatArabicBidi(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        return bidiFormatter.unicodeWrap(raw, true);
    }

    @SuppressWarnings("deprecation")
    private StaticLayout buildStaticLayout(String text, TextPaint paint, int width,
                                           Layout.Alignment alignment, TextDirectionHeuristic direction) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return StaticLayout.Builder.obtain(text, 0, text.length(), paint, width)
                    .setAlignment(alignment)
                    .setTextDirection(direction)
                    .setLineSpacing(0f, 1.1f)
                    .setIncludePad(false)
                    .setMaxLines(3)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .build();
        }
        return new StaticLayout(text, paint, width, alignment, 1.1f, 0f, false);
    }

    private void configureTextPaint(HudElement el, float textSize, float scale) {
        int style = Typeface.NORMAL;
        if (el.bold && el.italic) style = Typeface.BOLD_ITALIC;
        else if (el.bold) style = Typeface.BOLD;
        else if (el.italic) style = Typeface.ITALIC;

        Typeface base = Typeface.SANS_SERIF;
        if (FONT_SERIF.equals(el.fontFamily)) base = Typeface.SERIF;
        else if (FONT_MONOSPACE.equals(el.fontFamily)) base = Typeface.MONOSPACE;

        textPaint.setTypeface(Typeface.create(base, style));
        textPaint.setTextSize(textSize);
        textPaint.setColor(el.primaryColor);
        textPaint.setShadowLayer(Math.max(2f, 4f * scale), 0f, Math.max(1f, 2f * scale), Color.argb(220, 0, 0, 0));
    }

    private void notifyUpdated() {
        if (changeListener != null) {
            changeListener.onElementsUpdated();
        }
    }

    private static float clamp(float val, float min, float max) {
        return Math.max(min, Math.min(max, val));
    }

    private static int clampInt(int val, int min, int max) {
        return Math.max(min, Math.min(max, val));
    }

    public View createEditorPanel(Context ctx) {
        final Context context = ctx != null ? ctx : getContext();
        final int[] palette = new int[]{
                Color.WHITE,
                Color.parseColor("#FFF2B2"),
                Color.parseColor("#D4AF37"),
                Color.parseColor("#D4AF37"),
                Color.parseColor("#4FC3F7"),
                Color.parseColor("#81C784"),
                Color.parseColor("#FF8A65"),
                Color.argb(215, 16, 22, 36),
                Color.TRANSPARENT
        };
        final String[] paletteNames = new String[]{
                "أبيض", "ذهبي فاتح", "ذهبي ملكي", "ذهبي زخرفي", "سماوي", "أخضر", "برتقالي", "داكن شفاف", "شفاف"
        };
        final int[] colorTargets = new int[]{0, 1, 2, 3};
        final String[] colorTargetNames = new String[]{
                "لون رئيسي", "لون ثانوي", "لون الزخارف", "لون الخلفية"
        };

        final String[] fontFamilies = new String[]{FONT_SANS, FONT_SERIF, FONT_MONOSPACE};
        final String[] fontLabels = new String[]{"خط عادي (Sans)", "خط كلاسيكي (Serif)", "خط ثابت (Mono)"};

        ScrollView scroll = new ScrollView(context);
        scroll.setLayoutDirection(LAYOUT_DIRECTION_RTL);
        scroll.setBackgroundColor(Color.argb(238, 20, 24, 34));

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);
        scroll.addView(root);

        TextView header = new TextView(context);
        header.setText("محرر عناصر الواجهة الثابتة");
        header.setTextColor(Color.parseColor("#FFF2B2"));
        header.setTextSize(18f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(header);

        TextView lblActive = new TextView(context);
        lblActive.setText("العناصر النشطة:");
        lblActive.setTextColor(Color.WHITE);
        lblActive.setPadding(0, 10, 0, 4);
        root.addView(lblActive);

        final Spinner spinnerActive = new Spinner(context);
        root.addView(spinnerActive);

        TextView lblDeleted = new TextView(context);
        lblDeleted.setText("العناصر المحذوفة (لاسترجاع عنصر محدد):");
        lblDeleted.setTextColor(Color.parseColor("#FFCC80"));
        lblDeleted.setPadding(0, 8, 0, 4);
        root.addView(lblDeleted);

        LinearLayout deletedRow = new LinearLayout(context);
        deletedRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(deletedRow);

        final Spinner spinnerDeleted = new Spinner(context);
        deletedRow.addView(spinnerDeleted);

        Button btnRestoreSelected = new Button(context);
        btnRestoreSelected.setText("استرجاع المحدد");
        deletedRow.addView(btnRestoreSelected);

        final EditText inputText = new EditText(context);
        inputText.setHint("تعديل النص...");
        inputText.setTextColor(Color.WHITE);
        inputText.setHintTextColor(Color.LTGRAY);
        inputText.setTextDirection(TEXT_DIRECTION_ANY_RTL);
        root.addView(inputText);

        LinearLayout rowTextScale = new LinearLayout(context);
        rowTextScale.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(rowTextScale);

        Button btnApplyText = new Button(context); btnApplyText.setText("حفظ النص"); rowTextScale.addView(btnApplyText);
        Button btnScaleDown = new Button(context); btnScaleDown.setText("تصغير (-)"); rowTextScale.addView(btnScaleDown);
        Button btnScaleUp = new Button(context); btnScaleUp.setText("تكبير (+)"); rowTextScale.addView(btnScaleUp);

        TextView lblFrameSize = new TextView(context);
        lblFrameSize.setText("أبعاد الإطار (منفصلة عن حجم الكتابة):");
        lblFrameSize.setTextColor(Color.WHITE); lblFrameSize.setPadding(0, 10, 0, 4); root.addView(lblFrameSize);
        LinearLayout frameSizeRow = new LinearLayout(context);
        frameSizeRow.setOrientation(LinearLayout.HORIZONTAL); root.addView(frameSizeRow);
        Button widthDown = new Button(context); widthDown.setText("تقليل العرض"); frameSizeRow.addView(widthDown);
        Button widthUp = new Button(context); widthUp.setText("زيادة العرض"); frameSizeRow.addView(widthUp);
        Button heightDown = new Button(context); heightDown.setText("تقليل الارتفاع"); frameSizeRow.addView(heightDown);
        Button heightUp = new Button(context); heightUp.setText("زيادة الارتفاع"); frameSizeRow.addView(heightUp);

        TextView lblFont = new TextView(context);
        lblFont.setText("الخط والسمك والميل:");
        lblFont.setTextColor(Color.WHITE);
        lblFont.setPadding(0, 10, 0, 4);
        root.addView(lblFont);

        LinearLayout fontRow = new LinearLayout(context);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(fontRow);

        final Spinner spinnerFont = new Spinner(context);
        ArrayAdapter<String> fontAdapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, fontLabels);
        spinnerFont.setAdapter(fontAdapter);
        fontRow.addView(spinnerFont);

        final Button btnBold = new Button(context);
        fontRow.addView(btnBold);

        final Button btnItalic = new Button(context);
        fontRow.addView(btnItalic);

        TextView lblColor = new TextView(context);
        lblColor.setText("اختر نوع اللون ثم اللون:");
        lblColor.setTextColor(Color.WHITE);
        lblColor.setPadding(0, 10, 0, 4);
        root.addView(lblColor);

        final Spinner spinnerColorTarget = new Spinner(context);
        spinnerColorTarget.setAdapter(new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, colorTargetNames));
        root.addView(spinnerColorTarget);

        HorizontalScrollView colorScroll = new HorizontalScrollView(context);
        LinearLayout colorRow = new LinearLayout(context);
        colorRow.setOrientation(LinearLayout.HORIZONTAL);
        colorScroll.addView(colorRow);
        root.addView(colorScroll);

        TextView lblMove = new TextView(context);
        lblMove.setText("تحريك العنصر:");
        lblMove.setTextColor(Color.WHITE);
        lblMove.setPadding(0, 10, 0, 4);
        root.addView(lblMove);

        LinearLayout moveRow = new LinearLayout(context);
        moveRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(moveRow);

        Button btnLeft = new Button(context); btnLeft.setText("←"); moveRow.addView(btnLeft);
        Button btnUp = new Button(context); btnUp.setText("↑"); moveRow.addView(btnUp);
        Button btnDown = new Button(context); btnDown.setText("↓"); moveRow.addView(btnDown);
        Button btnRight = new Button(context); btnRight.setText("→"); moveRow.addView(btnRight);

        LinearLayout visLayerRow = new LinearLayout(context);
        visLayerRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(visLayerRow);

        Button btnToggleVis = new Button(context); btnToggleVis.setText("إظهار/إخفاء"); visLayerRow.addView(btnToggleVis);
        Button btnDelete = new Button(context); btnDelete.setText("حذف"); visLayerRow.addView(btnDelete);
        Button btnRestoreAll = new Button(context); btnRestoreAll.setText("استرجاع الكل"); visLayerRow.addView(btnRestoreAll);

        LinearLayout zRow = new LinearLayout(context);
        zRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(zRow);

        Button btnUpLayer = new Button(context); btnUpLayer.setText("طبقة للأعلى"); zRow.addView(btnUpLayer);
        Button btnDownLayer = new Button(context); btnDownLayer.setText("طبقة للأسفل"); zRow.addView(btnDownLayer);

        LinearLayout addUndoRow = new LinearLayout(context);
        addUndoRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(addUndoRow);

        Button btnAddText = new Button(context); btnAddText.setText("+ نص جديد"); addUndoRow.addView(btnAddText);
        Button btnAddBanner = new Button(context); btnAddBanner.setText("+ إطار جديد"); addUndoRow.addView(btnAddBanner);

        LinearLayout bottomActionsRow = new LinearLayout(context);
        bottomActionsRow.setOrientation(LinearLayout.HORIZONTAL);
        root.addView(bottomActionsRow);

        Button btnUndo = new Button(context); btnUndo.setText("تراجع"); bottomActionsRow.addView(btnUndo);
        Button btnReset = new Button(context); btnReset.setText("إعادة ضبط"); bottomActionsRow.addView(btnReset);

        final boolean[] syncingUi = new boolean[]{false};
        final int[] lastFontIndex = new int[]{0};
        final ArrayAdapter<HudElement> activeAdapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, new ArrayList<HudElement>());
        final ArrayAdapter<HudElement> deletedAdapter = new ArrayAdapter<>(context, android.R.layout.simple_spinner_dropdown_item, new ArrayList<HudElement>());
        spinnerActive.setAdapter(activeAdapter);
        spinnerDeleted.setAdapter(deletedAdapter);

        final Runnable updateStyleButtons = new Runnable() {
            @Override
            public void run() {
                HudElement sel = getSelectedElement();
                boolean b = sel != null && sel.bold;
                boolean it = sel != null && sel.italic;
                btnBold.setSelected(b);
                btnItalic.setSelected(it);
                btnBold.setText(b ? "عريض [مفعل]" : "عريض [غير مفعل]");
                btnItalic.setText(it ? "مائل [مفعل]" : "مائل [غير مفعل]");
                btnBold.setTextColor(b ? Color.parseColor("#FFF2B2") : Color.LTGRAY);
                btnItalic.setTextColor(it ? Color.parseColor("#FFF2B2") : Color.LTGRAY);
            }
        };

        final Runnable refreshLists = new Runnable() {
            @Override
            public void run() {
                syncingUi[0] = true;
                List<HudElement> active = getActiveElements();
                activeAdapter.clear();
                activeAdapter.addAll(active);
                activeAdapter.notifyDataSetChanged();

                HudElement sel = getSelectedElement();
                if (sel != null) {
                    for (int i = 0; i < active.size(); i++) {
                        if (active.get(i).id.equals(sel.id)) {
                            spinnerActive.setSelection(i, false);
                            break;
                        }
                    }
                    inputText.setText(sel.text);
                    for (int f = 0; f < fontFamilies.length; f++) {
                        if (fontFamilies[f].equals(sel.fontFamily)) {
                            lastFontIndex[0] = f;
                            spinnerFont.setSelection(f, false);
                            break;
                        }
                    }
                } else {
                    inputText.setText("");
                    lastFontIndex[0] = 0;
                    spinnerFont.setSelection(0, false);
                }

                List<HudElement> deleted = getDeletedElements();
                deletedAdapter.clear();
                deletedAdapter.addAll(deleted);
                deletedAdapter.notifyDataSetChanged();
                btnRestoreSelected.setEnabled(!deleted.isEmpty());
                updateStyleButtons.run();
                syncingUi[0] = false;
            }
        };

        for (int i = 0; i < palette.length; i++) {
            final int col = palette[i];
            Button cBtn = new Button(context);
            cBtn.setText(paletteNames[i]);
            cBtn.setTextColor(col == Color.WHITE || col == Color.parseColor("#FFF2B2") || col == Color.TRANSPARENT ? Color.BLACK : Color.WHITE);
            cBtn.setBackgroundColor(col == Color.TRANSPARENT ? Color.LTGRAY : col);
            cBtn.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    HudElement sel = getSelectedElement();
                    if (sel == null) return;
                    int target = colorTargets[spinnerColorTarget.getSelectedItemPosition()];
                    int p = sel.primaryColor;
                    int s = sel.secondaryColor;
                    int a = sel.accentColor;
                    int b = sel.bgColor;
                    if (target == 0) p = col;
                    else if (target == 1) s = col;
                    else if (target == 2) a = col;
                    else if (target == 3) b = col;
                    updateElementColors(sel.id, p, s, a, b, true);
                }
            });
            colorRow.addView(cBtn);
        }

        spinnerActive.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingUi[0]) return;
                HudElement chosen = (HudElement) parent.getItemAtPosition(position);
                if (chosen != null && !chosen.deleted) {
                    selectElement(chosen.id);
                    syncingUi[0] = true;
                    inputText.setText(chosen.text);
                    for (int f = 0; f < fontFamilies.length; f++) {
                        if (fontFamilies[f].equals(chosen.fontFamily)) {
                            lastFontIndex[0] = f;
                            spinnerFont.setSelection(f, false);
                            break;
                        }
                    }
                    updateStyleButtons.run();
                    syncingUi[0] = false;
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        spinnerFont.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                if (syncingUi[0] || position == lastFontIndex[0]) return;
                lastFontIndex[0] = position;
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    updateElementTypography(sel.id, fontFamilies[position], sel.bold, sel.italic, true);
                    updateStyleButtons.run();
                }
            }

            @Override
            public void onNothingSelected(AdapterView<?> parent) {
            }
        });

        btnBold.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    updateElementTypography(sel.id, sel.fontFamily, !sel.bold, sel.italic, true);
                    updateStyleButtons.run();
                }
            }
        });

        btnItalic.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    updateElementTypography(sel.id, sel.fontFamily, sel.bold, !sel.italic, true);
                    updateStyleButtons.run();
                }
            }
        });

        btnRestoreSelected.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                Object item = spinnerDeleted.getSelectedItem();
                if (item instanceof HudElement) {
                    restoreElement(((HudElement) item).id, true);
                    refreshLists.run();
                }
            }
        });

        btnApplyText.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    updateElementText(sel.id, inputText.getText().toString(), true);
                }
            }
        });

        btnScaleDown.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) updateElementScale(sel.id, sel.scale - 0.1f, true);
            }
        });

        btnScaleUp.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) updateElementScale(sel.id, sel.scale + 0.1f, true);
            }
        });

        widthDown.setOnClickListener(v -> { HudElement sel = getSelectedElement(); if (sel != null) updateElementFrameSize(sel.id, sel.widthScale - 0.05f, sel.heightScale, true); });
        widthUp.setOnClickListener(v -> { HudElement sel = getSelectedElement(); if (sel != null) updateElementFrameSize(sel.id, sel.widthScale + 0.05f, sel.heightScale, true); });
        heightDown.setOnClickListener(v -> { HudElement sel = getSelectedElement(); if (sel != null) updateElementFrameSize(sel.id, sel.widthScale, sel.heightScale - 0.05f, true); });
        heightUp.setOnClickListener(v -> { HudElement sel = getSelectedElement(); if (sel != null) updateElementFrameSize(sel.id, sel.widthScale, sel.heightScale + 0.05f, true); });

        btnLeft.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) updateElementPosition(sel.id, sel.normX - 0.02f, sel.normY, true);
            }
        });

        btnRight.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) updateElementPosition(sel.id, sel.normX + 0.02f, sel.normY, true);
            }
        });

        btnUp.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) updateElementPosition(sel.id, sel.normX, sel.normY - 0.02f, true);
            }
        });

        btnDown.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) updateElementPosition(sel.id, sel.normX, sel.normY + 0.02f, true);
            }
        });

        btnToggleVis.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    setElementVisible(sel.id, !sel.visible, true);
                    refreshLists.run();
                }
            }
        });

        btnDelete.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    setElementDeleted(sel.id, true, true);
                    refreshLists.run();
                }
            }
        });

        btnRestoreAll.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                restoreAllDeletedElements(true);
                refreshLists.run();
            }
        });

        btnUpLayer.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    moveElementLayer(sel.id, 1, true);
                    refreshLists.run();
                }
            }
        });

        btnDownLayer.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                HudElement sel = getSelectedElement();
                if (sel != null) {
                    moveElementLayer(sel.id, -1, true);
                    refreshLists.run();
                }
            }
        });

        btnAddText.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                String txt = inputText.getText().toString().trim();
                addCustomTextElement("نص جديد", txt.isEmpty() ? "أهلاً بك" : txt, 0.50f, 0.25f);
                refreshLists.run();
            }
        });

        btnAddBanner.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                String txt = inputText.getText().toString().trim();
                addCustomBannerElement("إطار جديد", txt.isEmpty() ? "عبارة جديدة" : txt, 0.50f, 0.68f);
                refreshLists.run();
            }
        });

        btnUndo.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                undoLastChange(true);
                refreshLists.run();
            }
        });

        btnReset.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                resetToDefaults(true);
                refreshLists.run();
            }
        });

        refreshLists.run();
        scroll.setLayoutParams(new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM
        ));
        return scroll;
    }
}