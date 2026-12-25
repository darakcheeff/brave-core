/* Copyright (c) 2026 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.settings;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.ColorUtils;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceGroupAdapter;
import androidx.preference.PreferenceScreen;
import androidx.preference.PreferenceViewHolder;

import org.chromium.base.supplier.MonotonicObservableSupplier;
import org.chromium.base.supplier.ObservableSuppliers;
import org.chromium.base.supplier.SettableMonotonicObservableSupplier;
import org.chromium.build.annotations.NonNull;
import org.chromium.chrome.R;
import org.chromium.chrome.browser.BraveRelaunchUtils;
import org.chromium.chrome.browser.profiles.BraveMultiProfileManager;
import org.chromium.chrome.browser.profiles.BraveProfileInfo;
import org.chromium.components.browser_ui.settings.ChromeBasePreference;
import org.chromium.components.browser_ui.settings.SettingsUtils;
import org.chromium.components.prefs.PrefService;
import org.chromium.components.user_prefs.UserPrefs;

import java.util.List;

/**
 * Settings fragment for Multi-Profile management, color theming, and split-screen window launches.
 */
public class BraveProfileSwitcherFragment extends BravePreferenceFragment
        implements Preference.OnPreferenceClickListener {

    public static final String PREF_PROFILES_CATEGORY = "profiles_list_category";
    public static final String PREF_ADD_PROFILE = "pref_add_profile";

    private final SettableMonotonicObservableSupplier<String> mPageTitle =
            ObservableSuppliers.createMonotonic();

    private PreferenceCategory mProfilesCategory;
    private ChromeBasePreference mAddProfilePref;

    private static final String PREF_UA_PRESET = "brave.profile.user_agent_preset";
    private static final String PREF_UA_CUSTOM = "brave.profile.user_agent_custom";

    private static final String[] UA_PRESET_KEYS = new String[] {
        "default",
        "chrome_windows",
        "chrome_macos",
        "chrome_linux",
        "chrome_android",
        "edge_windows",
        "yandex_windows",
        "yandex_android",
        "samsung_android",
        "firefox_windows",
        "safari_macos",
        "safari_ios",
        "custom"
    };

    private static final int[] UA_PRESET_LABELS = new int[] {
        R.string.brave_ua_preset_default,
        R.string.brave_ua_preset_chrome_windows,
        R.string.brave_ua_preset_chrome_macos,
        R.string.brave_ua_preset_chrome_linux,
        R.string.brave_ua_preset_chrome_android,
        R.string.brave_ua_preset_edge_windows,
        R.string.brave_ua_preset_yandex_windows,
        R.string.brave_ua_preset_yandex_android,
        R.string.brave_ua_preset_samsung_android,
        R.string.brave_ua_preset_firefox_windows,
        R.string.brave_ua_preset_safari_macos,
        R.string.brave_ua_preset_safari_ios,
        R.string.brave_ua_preset_custom
    };

    private static Drawable createProfileColorIcon(
            Context context, int profileColor, String displayName) {
        float density = context.getResources().getDisplayMetrics().density;
        int size = Math.max(1, (int) (40f * density));
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);

        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setStyle(Paint.Style.FILL);
        bgPaint.setColor(profileColor);
        float radius = size / 2f;
        canvas.drawCircle(radius, radius, radius, bgPaint);

        String letter = "P";
        if (!TextUtils.isEmpty(displayName)) {
            letter = displayName.trim().substring(0, 1).toUpperCase();
        }
        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.WHITE);
        textPaint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(18f * density);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float textY = radius - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(letter, radius, textY, textPaint);

        return new BitmapDrawable(context.getResources(), bmp);
    }

    /**
     * Preference row that draws a bold colored border around the currently active profile
     * and renders a true colored circular avatar with the profile's initial.
     */
    private static class ProfileItemPreference extends ChromeBasePreference {
        private final boolean mIsActive;
        private final int mProfileColor;
        private final String mDisplayName;

        ProfileItemPreference(
                Context context, boolean isActive, int profileColor, String displayName) {
            super(context);
            mIsActive = isActive;
            mProfileColor = profileColor;
            mDisplayName = displayName;
        }

        @Override
        public void onBindViewHolder(PreferenceViewHolder holder) {
            super.onBindViewHolder(holder);
            View itemView = holder.itemView;
            float density = itemView.getResources().getDisplayMetrics().density;

            // ChromeBasePreference applies a monochrome tint to android.R.id.icon;
            // clear it and apply a direct BitmapDrawable so the profile color renders cleanly.
            View iconRaw = holder.findViewById(android.R.id.icon);
            if (iconRaw instanceof ImageView) {
                ImageView iconView = (ImageView) iconRaw;
                iconView.setImageTintList(null);
                iconView.clearColorFilter();
                iconView.setImageDrawable(
                        createProfileColorIcon(
                                iconView.getContext(), mProfileColor, mDisplayName));
            }

            // Use setForeground so Chromium's Material 3 containment ItemDecoration /
            // background cannot overwrite or hide the active profile's bold border.
            if (mIsActive) {
                GradientDrawable border = new GradientDrawable();
                border.setShape(GradientDrawable.RECTANGLE);
                border.setCornerRadius(16f * density);
                border.setColor(ColorUtils.setAlphaComponent(mProfileColor, 36));
                border.setStroke((int) (3f * density), mProfileColor);
                itemView.setForeground(border);
            } else {
                itemView.setForeground(null);
            }
        }
    }

    @Override
    public void onCreatePreferences(@Nullable Bundle savedInstanceState, String rootKey) {
        SettingsUtils.addPreferencesFromResource(this, R.xml.brave_profile_switcher_preferences);
        mPageTitle.set(getString(R.string.brave_custom_profiles_title));

        mProfilesCategory = (PreferenceCategory) findPreference(PREF_PROFILES_CATEGORY);
        mAddProfilePref = (ChromeBasePreference) findPreference(PREF_ADD_PROFILE);

        if (mAddProfilePref != null) {
            mAddProfilePref.setOnPreferenceClickListener(this);
        }

        refreshProfilesList();
    }

    @Override
    protected @NonNull PreferenceGroupAdapter onCreateAdapter(
            @NonNull PreferenceScreen preferenceScreen) {
        return new BraveSettingsPreferenceGroupAdapter(preferenceScreen) {
            @Override
            protected boolean shouldClearIconTint(@NonNull Preference preference) {
                return preference instanceof ProfileItemPreference;
            }
        };
    }

    @Override
    public MonotonicObservableSupplier<String> getPageTitle() {
        return mPageTitle;
    }

    private String getLocalizedProfileName(BraveProfileInfo profile) {
        if (profile.isDefault() && "Personal".equals(profile.getName())) {
            return getString(R.string.brave_profiles_default_name);
        }
        return profile.getName();
    }

    private void refreshProfilesList() {
        Context context = getContext();
        if (context == null || mProfilesCategory == null) return;

        BraveMultiProfileManager manager = BraveMultiProfileManager.getInstance();
        mProfilesCategory.removeAll();

        List<BraveProfileInfo> profiles = manager.getProfiles();
        for (BraveProfileInfo profile : profiles) {
            int profileColor = profile.getAvatarColor();
            String baseName = getLocalizedProfileName(profile);
            ProfileItemPreference pref =
                    new ProfileItemPreference(context, profile.isCurrent(), profileColor, baseName);
            pref.setKey("profile_item_" + profile.getId());
            pref.setIcon(createProfileColorIcon(context, profileColor, baseName));

            String displayName = baseName;
            if (profile.isCurrent()) {
                displayName = displayName + " (" + getString(R.string.brave_profiles_current_badge) + ")";
            }
            pref.setTitle(displayName);

            pref.setSummary(
                    getString(
                            R.string.brave_profiles_storage_summary,
                            profile.getProfileDir()));

            pref.setOnPreferenceClickListener(p -> {
                showProfileOptionsDialog(profile);
                return true;
            });

            mProfilesCategory.addPreference(pref);
        }

        if (mAddProfilePref != null) {
            mProfilesCategory.addPreference(mAddProfilePref);
        }
    }

    private void showProfileOptionsDialog(BraveProfileInfo profile) {
        Context context = getContext();
        if (context == null) return;

        String displayName = getLocalizedProfileName(profile);
        AlertDialog.Builder builder = new AlertDialog.Builder(context);
        builder.setTitle(displayName);

        if (profile.isCurrent()) {
            String[] options = new String[] {getString(R.string.brave_profiles_option_edit)};
            builder.setItems(options, (dialog, which) -> {
                if (which == 0) {
                    showEditProfileDialog(profile);
                }
            });
        } else {
            String[] options = new String[] {
                getString(R.string.brave_profiles_option_switch),
                getString(R.string.brave_profiles_option_split),
                getString(R.string.brave_profiles_option_edit),
                getString(R.string.brave_profiles_option_delete)
            };
            builder.setItems(options, (dialog, which) -> {
                if (which == 0) {
                    confirmSwitchProfile(profile);
                } else if (which == 1) {
                    BraveMultiProfileManager.getInstance()
                            .launchProfileInAdjacentWindow(context, profile);
                    Toast.makeText(
                                    context,
                                    getString(R.string.brave_profiles_opening_adjacent, displayName),
                                    Toast.LENGTH_SHORT)
                            .show();
                } else if (which == 2) {
                    showEditProfileDialog(profile);
                } else if (which == 3) {
                    confirmDeleteProfile(profile);
                }
            });
        }

        builder.setNegativeButton(R.string.brave_profiles_cancel, null);
        builder.create().show();
    }

    private void confirmSwitchProfile(BraveProfileInfo profile) {
        Context context = getContext();
        if (context == null) return;
        String displayName = getLocalizedProfileName(profile);

        new AlertDialog.Builder(context)
                .setTitle(getString(R.string.brave_profiles_switch_title, displayName))
                .setMessage(R.string.brave_profiles_switch_message)
                .setPositiveButton(R.string.brave_profiles_switch_confirm, (dialog, which) -> {
                    BraveMultiProfileManager.getInstance().setActiveProfile(profile.getId());
                    BraveRelaunchUtils.restart();
                })
                .setNegativeButton(R.string.brave_profiles_cancel, null)
                .show();
    }

    private void confirmDeleteProfile(BraveProfileInfo profile) {
        Context context = getContext();
        if (context == null) return;
        String displayName = getLocalizedProfileName(profile);

        new AlertDialog.Builder(context)
                .setTitle(getString(R.string.brave_profiles_delete_title, displayName))
                .setMessage(getString(R.string.brave_profiles_delete_message, displayName))
                .setPositiveButton(R.string.brave_profiles_delete_confirm, (dialog, which) -> {
                    boolean success =
                            BraveMultiProfileManager.getInstance().deleteProfile(profile.getId());
                    if (success) {
                        Toast.makeText(context, R.string.brave_profiles_deleted_toast, Toast.LENGTH_SHORT)
                                .show();
                        refreshProfilesList();
                    } else {
                        Toast.makeText(
                                        context,
                                        R.string.brave_profiles_delete_failed_toast,
                                        Toast.LENGTH_SHORT)
                                .show();
                    }
                })
                .setNegativeButton(R.string.brave_profiles_cancel, null)
                .show();
    }

    private LinearLayout buildColorPickerRow(Context context, final int[] selectedColorIndex) {
        float density = context.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int topPad = (int) (8f * density);
        row.setPadding(0, topPad, 0, topPad);

        final View[] swatches = new View[BraveProfileInfo.AVATAR_COLORS.length];
        Runnable updateSwatches = () -> {
            for (int i = 0; i < swatches.length; i++) {
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(BraveProfileInfo.AVATAR_COLORS[i]);
                if (i == selectedColorIndex[0]) {
                    bg.setStroke((int) (3.5f * density), Color.WHITE);
                }
                swatches[i].setBackground(bg);
                swatches[i].setScaleX(i == selectedColorIndex[0] ? 1.15f : 1.0f);
                swatches[i].setScaleY(i == selectedColorIndex[0] ? 1.15f : 1.0f);
            }
        };

        int swatchSize = (int) (36f * density);
        int margin = (int) (10f * density);
        for (int i = 0; i < BraveProfileInfo.AVATAR_COLORS.length; i++) {
            final int idx = i;
            View swatch = new View(context);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(swatchSize, swatchSize);
            lp.setMargins(0, 0, margin, 0);
            swatch.setLayoutParams(lp);
            swatch.setOnClickListener(v -> {
                selectedColorIndex[0] = idx;
                updateSwatches.run();
            });
            swatches[i] = swatch;
            row.addView(swatch);
        }
        updateSwatches.run();
        return row;
    }

    private void showEditProfileDialog(BraveProfileInfo profile) {
        Context context = getContext();
        if (context == null) return;

        float density = getResources().getDisplayMetrics().density;
        int padding = (int) (20f * density);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padding, padding / 2, padding, padding / 2);

        final EditText input = new EditText(context);
        input.setHint(R.string.brave_profiles_name_hint);
        String currentName = getLocalizedProfileName(profile);
        input.setText(currentName);
        input.setSelection(currentName.length());
        container.addView(input);

        TextView colorLabel = new TextView(context);
        colorLabel.setText(R.string.brave_profiles_color_label);
        colorLabel.setPadding(0, (int) (12f * density), 0, (int) (4f * density));
        container.addView(colorLabel);

        final int[] selectedColor = new int[] {profile.getAvatarColorIndex()};
        container.addView(buildColorPickerRow(context, selectedColor));

        final Spinner[] uaSpinnerRef = new Spinner[1];
        final EditText[] uaCustomInputRef = new EditText[1];
        if (profile.isCurrent() && getProfile() != null) {
            PrefService prefs = UserPrefs.get(getProfile());
            String curPreset = prefs.getString(PREF_UA_PRESET);
            String curCustom = prefs.getString(PREF_UA_CUSTOM);

            TextView uaLabel = new TextView(context);
            uaLabel.setText(R.string.brave_profiles_ua_label);
            uaLabel.setPadding(0, (int) (12f * density), 0, (int) (4f * density));
            container.addView(uaLabel);

            String[] labels = new String[UA_PRESET_LABELS.length];
            int selIdx = 0;
            for (int i = 0; i < UA_PRESET_LABELS.length; i++) {
                labels[i] = getString(UA_PRESET_LABELS[i]);
                if (UA_PRESET_KEYS[i].equals(curPreset)) {
                    selIdx = i;
                }
            }
            Spinner uaSpinner = new Spinner(context);
            ArrayAdapter<String> adapter =
                    new ArrayAdapter<>(context, android.R.layout.simple_spinner_item, labels);
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            uaSpinner.setAdapter(adapter);
            uaSpinner.setSelection(selIdx);
            container.addView(uaSpinner);
            uaSpinnerRef[0] = uaSpinner;

            EditText customUaInput = new EditText(context);
            customUaInput.setHint(R.string.brave_profiles_ua_custom_hint);
            customUaInput.setText(curCustom);
            customUaInput.setVisibility("custom".equals(curPreset) ? View.VISIBLE : View.GONE);
            container.addView(customUaInput);
            uaCustomInputRef[0] = customUaInput;

            uaSpinner.setOnItemSelectedListener(
                    new AdapterView.OnItemSelectedListener() {
                        @Override
                        public void onItemSelected(
                                AdapterView<?> parent, View view, int position, long id) {
                            boolean isCustom = "custom".equals(UA_PRESET_KEYS[position]);
                            customUaInput.setVisibility(isCustom ? View.VISIBLE : View.GONE);
                        }

                        @Override
                        public void onNothingSelected(AdapterView<?> parent) {}
                    });
        }

        new AlertDialog.Builder(context)
                .setTitle(R.string.brave_profiles_edit_title)
                .setView(container)
                .setPositiveButton(R.string.brave_profiles_save, (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (!TextUtils.isEmpty(newName)) {
                        BraveMultiProfileManager.getInstance()
                                .updateProfile(profile.getId(), newName, selectedColor[0]);
                    }
                    if (profile.isCurrent() && getProfile() != null && uaSpinnerRef[0] != null) {
                        int pos = uaSpinnerRef[0].getSelectedItemPosition();
                        String presetKey =
                                (pos >= 0 && pos < UA_PRESET_KEYS.length)
                                        ? UA_PRESET_KEYS[pos]
                                        : "default";
                        PrefService prefs = UserPrefs.get(getProfile());
                        prefs.setString(PREF_UA_PRESET, presetKey);
                        if (uaCustomInputRef[0] != null) {
                            prefs.setString(
                                    PREF_UA_CUSTOM,
                                    uaCustomInputRef[0].getText().toString().trim());
                        }
                    }
                    refreshProfilesList();
                })
                .setNegativeButton(R.string.brave_profiles_cancel, null)
                .show();
    }

    private void showAddProfileDialog() {
        Context context = getContext();
        if (context == null) return;

        float density = getResources().getDisplayMetrics().density;
        int padding = (int) (20f * density);

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(padding, padding / 2, padding, padding / 2);

        final EditText input = new EditText(context);
        input.setHint(R.string.brave_profiles_create_hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        container.addView(input);

        TextView colorLabel = new TextView(context);
        colorLabel.setText(R.string.brave_profiles_color_label);
        colorLabel.setPadding(0, (int) (12f * density), 0, (int) (4f * density));
        container.addView(colorLabel);

        int defaultColorIdx =
                BraveMultiProfileManager.getInstance().getProfiles().size()
                        % BraveProfileInfo.AVATAR_COLORS.length;
        final int[] selectedColor = new int[] {defaultColorIdx};
        container.addView(buildColorPickerRow(context, selectedColor));

        new AlertDialog.Builder(context)
                .setTitle(R.string.brave_profiles_create_title)
                .setView(container)
                .setPositiveButton(R.string.brave_profiles_create, (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (TextUtils.isEmpty(name)) {
                        name =
                                getString(
                                        R.string.brave_profiles_numbered_name,
                                        BraveMultiProfileManager.getInstance().getProfiles().size()
                                                + 1);
                    }
                    BraveProfileInfo created =
                            BraveMultiProfileManager.getInstance()
                                    .createProfile(name, selectedColor[0]);
                    if (created != null) {
                        Toast.makeText(
                                        context,
                                        getString(R.string.brave_profiles_created_toast, created.getName()),
                                        Toast.LENGTH_SHORT)
                                .show();
                        refreshProfilesList();
                    } else {
                        Toast.makeText(context, R.string.brave_profiles_limit_toast, Toast.LENGTH_LONG)
                                .show();
                    }
                })
                .setNegativeButton(R.string.brave_profiles_cancel, null)
                .show();
    }

    @Override
    public boolean onPreferenceClick(Preference preference) {
        if (PREF_ADD_PROFILE.equals(preference.getKey())) {
            showAddProfileDialog();
            return true;
        }
        return false;
    }
}
