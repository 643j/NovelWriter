package com.mojian.writer.ui;

import android.app.Dialog;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.text.method.SingleLineTransformationMethod;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.mojian.writer.MainActivity;
import com.mojian.writer.R;
import com.mojian.writer.data.Store;
import com.mojian.writer.data.ai.AiException;
import com.mojian.writer.data.ai.AiHttpClient;
import com.mojian.writer.data.ai.AiJsonCodec;
import com.mojian.writer.data.ai.AiPresets;
import com.mojian.writer.data.ai.AiProofreader;
import com.mojian.writer.model.AiProfile;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.IntConsumer;

/**
 * Reusable model-provider and proofreading settings form.
 * Embedded both in SettingsScreen (PAGE_AI) and in a full-screen editor dialog.
 * Field edits persist immediately; API keys stay local and out of backups.
 */
public class AiSettingsPanel {
    private static final ExecutorService SHARED_EXECUTOR = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "mojian-ai-settings");
        t.setDaemon(true);
        return t;
    });

    private static final String[] TIMEOUT_OPTIONS = {"30 秒", "60 秒", "90 秒", "120 秒", "180 秒", "300 秒"};
    private static final int[] TIMEOUT_VALUES = {30, 60, 90, 120, 180, 300};

    private final MainActivity host;
    private final Store store;
    private final Theme.Palette p;
    private final Runnable onChanged;

    private final AiHttpClient httpClient = new AiHttpClient();
    private final AiProofreader runner = new AiProofreader(httpClient);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private LinearLayout rootColumn;
    private LinearLayout formContainer;
    private String editingId = "";
    private AiProfile draft;
    private TextView modelFetchStatus;
    private TextView activeNameView;
    private TextView activeSubView;
    private LinearLayout activeSelector;
    private TextView formHeaderTitle;
    private volatile boolean released;
    private int asyncToken;

    public AiSettingsPanel(MainActivity host, Store store, Theme.Palette p, Runnable onChanged) {
        this.host = host;
        this.store = store;
        this.p = p;
        this.onChanged = onChanged;
    }

    public View build() {
        released = false;
        rootColumn = Ui.column(host);
        rootColumn.setPadding(0, 0, 0, Ui.dp(host, 8));
        rootColumn.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                released = false;
            }

            @Override public void onViewDetachedFromWindow(View v) {
                released = true;
                httpClient.disconnectAll();
            }
        });

        ensureDraft();
        buildStaticSections(rootColumn);
        formContainer = Ui.column(host);
        rootColumn.addView(formContainer, Ui.matchWrap());
        renderForm();
        return rootColumn;
    }

    private void ensureDraft() {
        List<AiProfile> profiles = store.getAiProfiles();
        AiProfile active = store.getActiveAiProfile();
        if (active != null && containsId(profiles, editingId)) {
            draft = findById(profiles, editingId);
        } else if (active != null) {
            editingId = active.id;
            draft = active;
        } else if (!profiles.isEmpty()) {
            draft = profiles.get(0).copy();
            editingId = draft.id;
        } else {
            draft = AiPresets.PRESETS.get(0).createProfile("ai_" + System.currentTimeMillis());
            editingId = draft.id;
            store.saveAiProfile(draft, true);
        }
    }

    private static boolean containsId(List<AiProfile> profiles, String id) {
        if (id == null) return false;
        for (AiProfile p : profiles) if (id.equals(p.id)) return true;
        return false;
    }

    private static AiProfile findById(List<AiProfile> profiles, String id) {
        for (AiProfile p : profiles) if (p.id != null && p.id.equals(id)) return p.copy();
        return profiles.get(0).copy();
    }

    private void rebuildAll() {
        if (released || rootColumn == null) return;
        ensureDraft();
        rootColumn.removeAllViews();
        buildStaticSections(rootColumn);
        formContainer = Ui.column(host);
        rootColumn.addView(formContainer, Ui.matchWrap());
        renderForm();
    }

    private void buildStaticSections(LinearLayout parent) {
        addSectionLabel(parent, "模型配置档案", 4);
        LinearLayout card = card();
        LinearLayout.LayoutParams clp = Ui.matchWrap();
        parent.addView(card, clp);

        TextView label = Ui.text(host, "当前使用的模型配置", 13, p.onSurfaceVariant, 600);
        card.addView(label, Ui.matchWrap());

        // Active profile selector row.
        LinearLayout selector = Ui.row(host);
        selector.setGravity(Gravity.CENTER_VERTICAL);
        selector.setPadding(Ui.dp(host, 14), Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12));
        selector.setBackground(Ui.selectable(p.surfaceLow, Ui.dp(host, Ui.RADIUS_INPUT), p.ripple));
        selector.setClipToOutline(true);
        selector.setClickable(true);
        selector.setFocusable(true);
        LinearLayout.LayoutParams slp = Ui.matchWrap();
        slp.topMargin = Ui.dp(host, 8);
        card.addView(selector, slp);

        AiProfile active = store.getActiveAiProfile();
        LinearLayout selectorTexts = Ui.column(host);
        String activeTitle = active != null ? active.displayName() : "尚未配置模型";
        TextView activeName = Ui.text(host, activeTitle, 15, p.onSurface, 700);
        activeNameView = activeName;
        selectorTexts.addView(activeName, Ui.matchWrap());
        String sub = active != null
                ? active.protocolLabel() + " · " + (active.model.isEmpty() ? "未填写模型名" : active.model)
                : "点击选择或新建一个服务商配置";
        TextView activeSub = Ui.text(host, sub, 12, p.onSurfaceVariant, 500);
        activeSubView = activeSub;
        activeSelector = selector;
        LinearLayout.LayoutParams aslp = Ui.matchWrap();
        aslp.topMargin = Ui.dp(host, 2);
        selectorTexts.addView(activeSub, aslp);
        selector.addView(selectorTexts, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        selector.addView(Widgets.icon(host, R.drawable.ic_arrow_down, p.onSurfaceVariant, 20));
        selector.setContentDescription("切换当前模型配置，当前为 " + activeTitle);
        selector.setOnClickListener(v -> showProfilePicker());

        LinearLayout actionRow = Ui.row(host);
        LinearLayout.LayoutParams arlp = Ui.matchWrap();
        arlp.topMargin = Ui.dp(host, 12);
        card.addView(actionRow, arlp);

        LinearLayout addBtn = Widgets.buttonTonal(host, p, "新增配置", R.drawable.ic_add);
        LinearLayout.LayoutParams ablp = Ui.wrapWrap();
        ablp.setMarginEnd(Ui.dp(host, 8));
        actionRow.addView(addBtn, ablp);
        addBtn.setOnClickListener(v -> showPresetPicker(true));

        LinearLayout presetBtn = Widgets.buttonOutlined(host, p, "套用服务商模板", 0);
        actionRow.addView(presetBtn, Ui.wrapWrap());
        presetBtn.setOnClickListener(v -> showPresetPicker(false));
    }

    private void renderForm() {
        if (formContainer == null || draft == null) return;
        formContainer.removeAllViews();

        LinearLayout card = card();
        LinearLayout.LayoutParams clp = Ui.matchWrap();
        clp.topMargin = Ui.dp(host, 12);
        formContainer.addView(card, clp);

        // Header with profile label + delete button.
        LinearLayout head = Ui.row(host);
        TextView headTitle = Ui.text(host, "编辑配置 · " + draft.displayName(), 14, p.primary, 700);
        formHeaderTitle = headTitle;
        head.addView(headTitle, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        List<AiProfile> all = store.getAiProfiles();
        if (all.size() > 1) {
            TextView del = Ui.text(host, "删除此配置", 12.5f, p.error, 600);
            del.setPadding(Ui.dp(host, 10), Ui.dp(host, 6), Ui.dp(host, 4), Ui.dp(host, 6));
            del.setClickable(true);
            del.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 10), p.ripple));
            del.setOnClickListener(v -> confirmDeleteProfile());
            head.addView(del);
        }
        card.addView(head, Ui.matchWrap());

        boolean isActiveProfile = draft.id.equals(store.getActiveAiProfileId());
        LinearLayout useRow = Ui.row(host);
        useRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams urlp = Ui.matchWrap();
        urlp.topMargin = Ui.dp(host, 6);
        card.addView(useRow, urlp);
        TextView activeState = Ui.text(host,
                isActiveProfile ? "● 当前校对正在使用此配置（修改会自动保存）" : "此配置尚未设为当前使用",
                12, isActiveProfile ? p.primary : p.onSurfaceVariant, 500);
        useRow.addView(activeState, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!isActiveProfile) {
            TextView useBtn = Ui.text(host, "设为当前", 12.5f, p.primary, 700);
            useBtn.setPadding(Ui.dp(host, 12), Ui.dp(host, 6), Ui.dp(host, 4), Ui.dp(host, 6));
            useBtn.setClickable(true);
            useBtn.setBackground(Ui.selectable(p.primaryContainer, Ui.dp(host, 10), p.ripple));
            useBtn.setOnClickListener(v -> {
                persistDraft();
                store.setActiveAiProfile(draft.id);
                rebuildAll();
                notifyChanged();
            });
            useRow.addView(useBtn);
        }

        // Name
        addFieldLabel(card, "配置名称", 14);
        EditText nameField = inputField("例如：DeepSeek 官方 / 本地 Ollama", false);
        nameField.setText(draft.name == null ? "" : draft.name);
        bindProfileText(nameField, value -> draft.name = value);
        addWithMargin(card, nameField, 6);

        // Protocol
        addFieldLabel(card, "接口协议", 14);
        final String[] protocolLabels = AiProfile.PROTOCOL_LABELS.clone();
        LinearLayout protoField = dropdownField(protocolLabels[draft.protocol],
                v -> host.showActions("选择接口协议", protocolLabels, new int[protocolLabels.length], -1,
                        index -> {
                            if (index == draft.protocol) return;
                            draft.protocol = AiProfile.clampProtocol(index);
                            persistDraft();
                            renderForm();
                            notifyChanged();
                        }));
        addWithMargin(card, protoField, 6);

        // Base URL + live resolved endpoint preview
        addFieldLabel(card, "接口地址 Base URL", 14);
        EditText urlField = inputField(baseUrlHint(draft.protocol), false);
        urlField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        urlField.setText(draft.baseUrl == null ? "" : draft.baseUrl);
        TextView endpointPreview = Ui.text(host, "", 11.5f, p.onSurfaceVariant, 500);
        endpointPreview.setTextIsSelectable(true);
        Runnable updatePreview = () -> {
            draft.baseUrl = urlField.getText().toString();
            try {
                String resolved = AiJsonCodec.resolveChatEndpoint(draft);
                endpointPreview.setText("实际请求：" + resolved);
            } catch (RuntimeException e) {
                endpointPreview.setText("实际请求地址待补全");
            }
        };
        updatePreview.run();
        urlField.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                if (s.toString().equals(draft.baseUrl)) return;
                updatePreview.run();
                persistDraft();
                notifyChanged();
            }
        });
        addWithMargin(card, urlField, 6);
        LinearLayout.LayoutParams eplp = Ui.matchWrap();
        eplp.topMargin = Ui.dp(host, 5);
        card.addView(endpointPreview, eplp);

        // API key with visibility toggle
        addFieldLabel(card, "API Key" + (draft.protocol == AiProfile.PROTOCOL_OPENAI
                && isLocalUrl(draft.baseUrl) ? "（本地服务可留空）" : ""), 14);
        LinearLayout keyRow = Ui.row(host);
        final boolean[] showingKey = {false};
        EditText keyField = inputField("sk-…", false);
        keyField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keyField.setTransformationMethod(PasswordTransformationMethod.getInstance());
        keyField.setText(draft.apiKey == null ? "" : draft.apiKey);
        bindProfileText(keyField, value -> draft.apiKey = value);
        keyRow.addView(keyField, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final ImageView eyeBtn = Widgets.iconButton(host, R.drawable.ic_visibility, p.onSurfaceVariant,
                p.ripple, "显示或隐藏密钥");
        LinearLayout.LayoutParams eyelp = new LinearLayout.LayoutParams(Ui.dp(host, 44), Ui.dp(host, 44));
        eyelp.setMarginStart(Ui.dp(host, 6));
        keyRow.addView(eyeBtn, eyelp);
        eyeBtn.setOnClickListener(v -> {
            String txt = keyField.getText().toString();
            showingKey[0] = !showingKey[0];
            if (showingKey[0]) {
                keyField.setTransformationMethod(SingleLineTransformationMethod.getInstance());
            } else {
                keyField.setTransformationMethod(PasswordTransformationMethod.getInstance());
            }
            keyField.setText(txt);
            keyField.setSelection(txt.length());
            eyeBtn.setAlpha(showingKey[0] ? 1f : 0.6f);
        });
        addWithMargin(card, keyRow, 6);

        // Model name + fetch list
        addFieldLabel(card, "模型名称 Model", 14);
        LinearLayout modelRow = Ui.row(host);
        EditText modelField = inputField("输入模型 ID，或点右侧获取模型列表", false);
        modelField.setText(draft.model == null ? "" : draft.model);
        bindProfileText(modelField, value -> draft.model = value);
        modelRow.addView(modelField, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout fetchBtn = Widgets.buttonTonal(host, p, "获取模型", 0);
        LinearLayout.LayoutParams fblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(host, 48));
        fblp.setMarginStart(Ui.dp(host, 8));
        modelRow.addView(fetchBtn, fblp);
        addWithMargin(card, modelRow, 6);
        modelFetchStatus = Ui.text(host, "", 11.5f, p.onSurfaceVariant, 500);
        modelFetchStatus.setTextIsSelectable(true);
        LinearLayout.LayoutParams mfslp = Ui.matchWrap();
        mfslp.topMargin = Ui.dp(host, 4);
        card.addView(modelFetchStatus, mfslp);
        fetchBtn.setOnClickListener(v -> fetchModelsInto(modelField, modelFetchStatus));

        // Temperature slider
        int tempStep = Math.round(AiProfile.clampTemperature(draft.temperature) * 20f);
        LinearLayout tempHeader = Ui.row(host);
        tempHeader.addView(Ui.text(host, "随机性 Temperature", 13.5f, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView tempValue = Ui.text(host, formatTemp(tempStep), 13, p.primary, 700);
        tempHeader.addView(tempValue);
        addWithMargin(card, tempHeader, 16);
        SliderView tempSlider = new SliderView(host, p, 0, 20, 1, tempStep);
        tempSlider.setContentDescription("Temperature " + formatTemp(tempStep));
        LinearLayout.LayoutParams tslp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 44));
        card.addView(tempSlider, tslp);
        tempSlider.setOnValueChangeListener((value, fromUser) -> {
            tempValue.setText(formatTemp(value));
            tempSlider.setContentDescription("Temperature " + formatTemp(value));
            draft.temperature = value / 20f;
            persistDraft();
            notifyChanged();
        });
        TextView tempHint = Ui.text(host, "校对建议保持较低随机性（0.1～0.3），结果更稳定",
                11.5f, p.onSurfaceVariant, 500);
        card.addView(tempHint, Ui.matchWrap());

        // Timeout
        addFieldLabel(card, "请求超时时间", 12);
        int timeoutIdx = 2;
        for (int i = 0; i < TIMEOUT_VALUES.length; i++) {
            if (TIMEOUT_VALUES[i] == draft.timeoutSeconds) timeoutIdx = i;
        }
        final String[] timeoutLabels = TIMEOUT_OPTIONS;
        LinearLayout timeoutField = dropdownField(TIMEOUT_OPTIONS[timeoutIdx],
                v -> host.showActions("请求超时时间", timeoutLabels, new int[timeoutLabels.length], -1,
                        index -> {
                            draft.timeoutSeconds = TIMEOUT_VALUES[index];
                            persistDraft();
                            renderForm();
                        }));
        addWithMargin(card, timeoutField, 6);

        // Test connection
        LinearLayout testBtn = Widgets.buttonFilled(host, p, "测试连接", R.drawable.ic_proofread);
        LinearLayout.LayoutParams tblp = Ui.matchWrap();
        tblp.topMargin = Ui.dp(host, 18);
        card.addView(testBtn, tblp);
        TextView testResult = Ui.text(host, "", 12.5f, p.onSurfaceVariant, 500);
        testResult.setLineSpacing(0, 1.2f);
        testResult.setTextIsSelectable(true);
        LinearLayout.LayoutParams trlp = Ui.matchWrap();
        trlp.topMargin = Ui.dp(host, 8);
        card.addView(testResult, trlp);
        testBtn.setOnClickListener(v -> testConnection(testBtn, testResult));

        // Proofread preferences
        addSectionLabel(formContainer, "校对偏好", 20);
        LinearLayout prefCard = card();
        formContainer.addView(prefCard, Ui.matchWrap());

        LinearLayout switchRow = Ui.row(host);
        switchRow.setGravity(Gravity.CENTER_VERTICAL);
        switchRow.setPadding(Ui.dp(host, 4), Ui.dp(host, 8), Ui.dp(host, 4), Ui.dp(host, 8));
        switchRow.setClickable(true);
        LinearLayout switchTexts = Ui.column(host);
        switchTexts.addView(Ui.text(host, "保守校对模式", 15, p.onSurface, 600), Ui.matchWrap());
        TextView swSub = Ui.text(host, "只纠正错别字与明显语病，不润色文风、不改写剧情",
                12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams swslp = Ui.matchWrap();
        swslp.topMargin = Ui.dp(host, 2);
        switchTexts.addView(swSub, swslp);
        switchRow.addView(switchTexts, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        MaterialSwitch sw = Widgets.materialSwitch(host, p);
        sw.setChecked(store.isAiConservative());
        sw.setContentDescription("保守校对模式" + (sw.isChecked() ? "，已开启" : "，已关闭"));
        sw.setOnCheckedChangeListener((view, checked) -> {
            store.setAiConservative(checked);
            view.setContentDescription("保守校对模式" + (checked ? "，已开启" : "，已关闭"));
            notifyChanged();
        });
        LinearLayout.LayoutParams swlp = Ui.wrapWrap();
        swlp.setMarginStart(Ui.dp(host, 10));
        switchRow.addView(sw, swlp);
        switchRow.setOnClickListener(v -> sw.performClick());
        prefCard.addView(switchRow, Ui.matchWrap());

        addFieldLabel(prefCard, "自定义校对要求（可选）", 12);
        EditText extraField = inputField("例如：保留古风语感与人物口癖；专有名词以设定集为准；不要合并段落……", true);
        extraField.setText(store.getAiExtraPrompt());
        extraField.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                store.setAiExtraPrompt(s == null ? "" : s.toString());
            }
        });
        addWithMargin(prefCard, extraField, 8);

        TextView privacy = Ui.text(host,
                "隐私说明：API Key 仅保存在本机应用私有目录，不会写入导出的备份文件。只有你主动点击校对、测试或拉取模型时，应用才会连接你配置的接口地址。",
                11.5f, p.onSurfaceVariant, 500);
        privacy.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams plp = Ui.matchWrap();
        plp.topMargin = Ui.dp(host, 14);
        plp.leftMargin = Ui.dp(host, 4);
        plp.rightMargin = Ui.dp(host, 4);
        formContainer.addView(privacy, plp);
    }

    private void persistDraft() {
        if (draft == null) return;
        boolean active = draft.id != null && draft.id.equals(store.getActiveAiProfileId());
        store.saveAiProfile(draft, active);
    }

    private void notifyChanged() {
        refreshLiveSummaries();
        if (onChanged != null) onChanged.run();
    }

    /** Updates the active-profile summary card and form header without rebuilding views. */
    private void refreshLiveSummaries() {
        if (draft == null) return;
        if (formHeaderTitle != null) {
            formHeaderTitle.setText("编辑配置 · " + draft.displayName());
        }
        boolean draftIsActive = draft.id != null && draft.id.equals(store.getActiveAiProfileId());
        if (draftIsActive && activeNameView != null) {
            activeNameView.setText(draft.displayName());
            String sub = draft.protocolLabel() + " · "
                    + (draft.model == null || draft.model.isEmpty() ? "未填写模型名" : draft.model);
            if (activeSubView != null) activeSubView.setText(sub);
            if (activeSelector != null) {
                activeSelector.setContentDescription("切换当前模型配置，当前为 " + draft.displayName());
            }
        }
    }

    private void bindProfileText(EditText field, Consumer<String> setter) {
        field.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                String value = s == null ? "" : s.toString();
                setter.accept(value);
                persistDraft();
                notifyChanged();
            }
        });
    }

    private void confirmDeleteProfile() {
        if (draft == null) return;
        host.showConfirm("删除配置「" + draft.displayName() + "」？",
                "只会删除此模型配置与对应密钥，不影响你的小说与章节。",
                "删除", true, () -> {
                    store.deleteAiProfile(draft.id);
                    editingId = "";
                    ensureDraft();
                    rebuildAll();
                    notifyChanged();
                    host.snack("已删除模型配置");
                });
    }

    private void showProfilePicker() {
        List<AiProfile> profiles = store.getAiProfiles();
        String activeId = store.getActiveAiProfileId();
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 20), Ui.dp(host, 4), Ui.dp(host, 20), Ui.dp(host, 16));
        content.addView(Ui.serif(host, "选择当前模型配置", 20, p.onSurface, 700), Ui.matchWrap());
        TextView hint = Ui.text(host, "校对与测试连接会使用选中的配置", 12, p.onSurfaceVariant, 500);
        LinearLayout.LayoutParams hlp = Ui.matchWrap();
        hlp.topMargin = Ui.dp(host, 4);
        hlp.bottomMargin = Ui.dp(host, 12);
        content.addView(hint, hlp);

        Dialog sheet = host.showSheet(content);
        for (AiProfile profile : profiles) {
            boolean active = profile.id.equals(activeId);
            LinearLayout row = Ui.row(host);
            row.setPadding(Ui.dp(host, 14), Ui.dp(host, 11), Ui.dp(host, 14), Ui.dp(host, 11));
            row.setBackground(Ui.selectable(active ? p.primaryContainer : Color.TRANSPARENT,
                    Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
            row.setClickable(true);
            LinearLayout texts = Ui.column(host);
            texts.addView(Ui.text(host, profile.displayName(), 15, active ? p.onPrimaryContainer : p.onSurface,
                    active ? 700 : 600), Ui.matchWrap());
            texts.addView(Ui.text(host, profile.protocolLabel() + " · "
                    + (profile.model.isEmpty() ? "未填模型" : profile.model), 12, p.onSurfaceVariant, 500), Ui.matchWrap());
            row.addView(texts, Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            if (active) row.addView(Widgets.icon(host, R.drawable.ic_check, p.onPrimaryContainer, 20));
            row.setOnClickListener(v -> {
                sheet.dismiss();
                store.setActiveAiProfile(profile.id);
                editingId = profile.id;
                ensureDraft();
                rebuildAll();
                notifyChanged();
            });
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, 4);
            content.addView(row, rlp);
        }

        LinearLayout addRow = Ui.row(host);
        addRow.setGravity(Gravity.CENTER);
        addRow.setPadding(0, Ui.dp(host, 14), 0, 0);
        LinearLayout newBtn = Widgets.buttonTonal(host, p, "新增配置（选服务商模板）", R.drawable.ic_add);
        addRow.addView(newBtn);
        content.addView(addRow, Ui.matchWrap());
        newBtn.setOnClickListener(v -> {
            sheet.dismiss();
            showPresetPicker(true);
        });
    }

    private void showPresetPicker(boolean createNew) {
        String[] labels = new String[AiPresets.PRESETS.size()];
        String[] subs = new String[AiPresets.PRESETS.size()];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = AiPresets.PRESETS.get(i).label;
            subs[i] = AiPresets.PRESETS.get(i).description;
        }
        showOptionSheet(createNew ? "选择服务商模板新建配置" : "套用服务商模板（覆盖当前地址与协议）",
                labels, subs, -1, index -> {
                    AiPresets.Preset preset = AiPresets.PRESETS.get(index);
                    if (createNew) {
                        AiProfile fresh = preset.createProfile("ai_" + System.currentTimeMillis());
                        store.saveAiProfile(fresh, true);
                        editingId = fresh.id;
                        draft = fresh.copy();
                    } else {
                        draft.name = preset.label;
                        draft.protocol = preset.protocol;
                        draft.baseUrl = preset.baseUrl;
                        draft.model = preset.model;
                        persistDraft();
                    }
                    ensureDraft();
                    rebuildAll();
                    notifyChanged();
                    host.snack(createNew
                            ? "已创建「" + preset.label + "」配置，请填写 API Key"
                            : "已填入「" + preset.label + "」模板参数");
                });
    }

    private void showOptionSheet(String title, String[] options, String[] subtitles, int selectedIndex,
                                 IntConsumer onPick) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 20), Ui.dp(host, 4), Ui.dp(host, 20), Ui.dp(host, 16));
        TextView header = Ui.serif(host, title, 19, p.onSurface, 700);
        LinearLayout.LayoutParams hlp = Ui.matchWrap();
        hlp.bottomMargin = Ui.dp(host, 8);
        content.addView(header, hlp);
        Dialog sheet = host.showSheet(content);
        for (int i = 0; i < options.length; i++) {
            final int index = i;
            LinearLayout row = Ui.column(host);
            row.setPadding(Ui.dp(host, 14), Ui.dp(host, 10), Ui.dp(host, 14), Ui.dp(host, 10));
            row.setBackground(Ui.selectable(i == selectedIndex ? p.primaryContainer : Color.TRANSPARENT,
                    Ui.dp(host, Ui.RADIUS_BUTTON), p.ripple));
            row.setClickable(true);
            row.addView(Ui.text(host, options[i], 15, i == selectedIndex ? p.onPrimaryContainer : p.onSurface,
                    i == selectedIndex ? 700 : 600), Ui.matchWrap());
            if (subtitles != null && i < subtitles.length && subtitles[i] != null) {
                TextView sub = Ui.text(host, subtitles[i], 12, p.onSurfaceVariant, 500);
                LinearLayout.LayoutParams slp = Ui.matchWrap();
                slp.topMargin = Ui.dp(host, 2);
                row.addView(sub, slp);
            }
            row.setOnClickListener(v -> {
                sheet.dismiss();
                onPick.accept(index);
            });
            LinearLayout.LayoutParams rlp = Ui.matchWrap();
            rlp.topMargin = Ui.dp(host, 2);
            content.addView(row, rlp);
        }
    }

    private void fetchModelsInto(EditText modelField, TextView statusView) {
        persistDraft();
        final AiProfile requestProfile = draft.copy();
        final int token = ++asyncToken;
        statusView.setTextColor(p.primary);
        statusView.setText("正在从接口拉取模型列表…");
        SHARED_EXECUTOR.execute(() -> {
            String error = null;
            List<String> models = new ArrayList<>();
            try {
                models = runner.fetchModels(requestProfile, () -> released || token != asyncToken);
            } catch (AiException e) {
                error = e.getMessage();
            }
            final String err = error;
            final List<String> result = models;
            mainHandler.post(() -> {
                if (released || token != asyncToken) return;
                if (err != null) {
                    statusView.setTextColor(p.error);
                    statusView.setText("拉取失败：" + err + "（也可手动输入模型名称）");
                    return;
                }
                statusView.setTextColor(p.primary);
                statusView.setText("已获取 " + result.size() + " 个可用模型");
                showSearchableModelPicker(result, modelField);
            });
        });
    }

    private void showSearchableModelPicker(List<String> models, EditText modelField) {
        LinearLayout content = Ui.column(host);
        content.setPadding(Ui.dp(host, 20), Ui.dp(host, 4), Ui.dp(host, 20), Ui.dp(host, 14));
        TextView title = Ui.serif(host, "选择模型（共 " + models.size() + " 个）", 19, p.onSurface, 700);
        content.addView(title, Ui.matchWrap());
        EditText filter = inputField("输入关键字筛选模型…", false);
        LinearLayout.LayoutParams flp = Ui.matchWrap();
        flp.topMargin = Ui.dp(host, 10);
        flp.bottomMargin = Ui.dp(host, 8);
        content.addView(filter, flp);

        ScrollView scroll = new ScrollView(host);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = Ui.column(host);
        scroll.addView(list, Ui.matchWrap());
        content.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(host, 380)));
        Dialog sheet = host.showSheet(content);

        Runnable populate = () -> {
            String q = filter.getText().toString().trim().toLowerCase(Locale.US);
            list.removeAllViews();
            int shown = 0;
            for (String m : models) {
                if (!q.isEmpty() && !m.toLowerCase(Locale.US).contains(q)) continue;
                final String modelId = m;
                TextView item = Ui.text(host, modelId, 14.5f, p.onSurface, 500);
                item.setPadding(Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12), Ui.dp(host, 12));
                item.setBackground(Ui.selectable(Color.TRANSPARENT, Ui.dp(host, 10), p.ripple));
                item.setClickable(true);
                item.setOnClickListener(v -> {
                    sheet.dismiss();
                    modelField.setText(modelId);
                    modelField.setSelection(modelId.length());
                    draft.model = modelId;
                    persistDraft();
                    notifyChanged();
                    host.snack("已选择模型：" + modelId);
                });
                list.addView(item, Ui.matchWrap());
                if (++shown >= 300) break;
            }
            if (shown == 0) {
                TextView empty = Ui.text(host, "没有匹配的模型，可直接在输入框填写模型名",
                        13, p.onSurfaceVariant, 500);
                empty.setPadding(Ui.dp(host, 12), Ui.dp(host, 16), Ui.dp(host, 12), Ui.dp(host, 16));
                list.addView(empty);
            }
        };
        filter.addTextChangedListener(new SimpleWatcher() {
            @Override public void afterTextChanged(Editable s) {
                populate.run();
            }
        });
        populate.run();
    }

    private void testConnection(LinearLayout button, TextView resultView) {
        persistDraft();
        final AiProfile profile = draft.copy();
        final int token = ++asyncToken;
        button.setEnabled(false);
        button.setAlpha(0.6f);
        resultView.setTextColor(p.onSurfaceVariant);
        resultView.setText("正在连接 " + profile.model + " 测试…（最长等待 "
                + profile.timeoutSeconds + " 秒）");
        SHARED_EXECUTOR.execute(() -> {
            String msg = null;
            boolean ok = false;
            long start = System.currentTimeMillis();
            try {
                msg = runner.testConnection(profile, () -> released || token != asyncToken);
                ok = true;
            } catch (AiException e) {
                msg = e.getMessage();
            }
            final String finalMsg = msg;
            final boolean success = ok;
            final long cost = System.currentTimeMillis() - start;
            mainHandler.post(() -> {
                if (released || token != asyncToken || resultView.getParent() == null) return;
                button.setEnabled(true);
                button.setAlpha(1f);
                resultView.setTextColor(success ? p.primary : p.error);
                resultView.setText((success ? "✓ " : "✗ ") + finalMsg
                        + "\n耗时 " + cost + " ms");
                if (success) notifyChanged();
            });
        });
    }

    // ---------------------------------------------------------- view helpers

    private LinearLayout card() {
        LinearLayout card = Ui.column(host);
        int top = Theme.blend(p.surfaceContainer, p.surfaceLow, p.dark ? 0.12f : 0.22f);
        card.setBackground(Ui.gradientStroke(top, p.surfaceContainer,
                Theme.alpha(p.outlineVariant, 0.34f), Ui.dp(host, 1), Ui.dp(host, 20)));
        card.setElevation(Ui.dp(host, 1f));
        card.setPadding(Ui.dp(host, 16), Ui.dp(host, 14), Ui.dp(host, 16), Ui.dp(host, 16));
        card.setClipToOutline(true);
        return card;
    }

    private void addSectionLabel(LinearLayout parent, String label, int topMarginDp) {
        TextView tv = Ui.text(host, label, 13.5f, p.primary, 700);
        tv.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lp = Ui.wrapWrap();
        lp.topMargin = Ui.dp(host, topMarginDp);
        lp.bottomMargin = Ui.dp(host, 8);
        lp.leftMargin = Ui.dp(host, 4);
        parent.addView(tv, lp);
    }

    private void addFieldLabel(LinearLayout parent, String label, int topMarginDp) {
        TextView tv = Ui.text(host, label, 13, p.onSurface, 600);
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(host, topMarginDp);
        parent.addView(tv, lp);
    }

    private void addWithMargin(LinearLayout parent, View child, int topMarginDp) {
        LinearLayout.LayoutParams lp = Ui.matchWrap();
        lp.topMargin = Ui.dp(host, topMarginDp);
        parent.addView(child, lp);
    }

    private EditText inputField(String hint, boolean multiline) {
        EditText field = Widgets.textField(host, p, hint, multiline);
        field.setTextSize(14.5f);
        if (!multiline) {
            field.setInputType(InputType.TYPE_CLASS_TEXT);
        }
        return field;
    }

    private LinearLayout dropdownField(String value, IntConsumer onClick) {
        LinearLayout field = Ui.row(host);
        field.setGravity(Gravity.CENTER_VERTICAL);
        field.setMinimumHeight(Ui.dp(host, 50));
        field.setPadding(Ui.dp(host, 14), 0, Ui.dp(host, 12), 0);
        field.setBackground(Ui.selectable(p.surfaceLow, Ui.dp(host, Ui.RADIUS_INPUT), p.ripple));
        field.setClipToOutline(true);
        field.setClickable(true);
        field.setFocusable(true);
        field.addView(Ui.text(host, value, 14.5f, p.onSurface, 600),
                Ui.lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        field.addView(Widgets.icon(host, R.drawable.ic_arrow_down, p.onSurfaceVariant, 18));
        field.setOnClickListener(v -> onClick.accept(0));
        return field;
    }

    private static String formatTemp(int step) {
        return String.format(Locale.CHINA, "%.2f", step / 20f);
    }

    private static String baseUrlHint(int protocol) {
        if (protocol == AiProfile.PROTOCOL_ANTHROPIC) return "https://api.anthropic.com 或 https://…/v1";
        if (protocol == AiProfile.PROTOCOL_GEMINI) return "https://generativelanguage.googleapis.com/v1beta";
        return "https://api.deepseek.com/v1 或本地 http://127.0.0.1:11434/v1";
    }

    private static boolean isLocalUrl(String url) {
        if (url == null) return false;
        String u = url.toLowerCase(Locale.US);
        return u.contains("127.0.0.1") || u.contains("localhost") || u.startsWith("http://192.168.");
    }

    private abstract static class SimpleWatcher implements TextWatcher {
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
    }
}
