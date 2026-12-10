/* Copyright (c) 2026 The Brave Authors. All rights reserved.
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this file,
 * You can obtain one at https://mozilla.org/MPL/2.0/. */

package org.chromium.chrome.browser.settings;

import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.content.res.AppCompatResources;
import androidx.core.graphics.ColorUtils;
import androidx.core.graphics.drawable.DrawableCompat;
import androidx.preference.Preference;
import androidx.preference.PreferenceCategory;
import androidx.preference.PreferenceViewHolder;

import org.chromium.base.supplier.MonotonicObservableSupplier;
import org.chromium.base.supplier.ObservableSuppliers;
import org.chromium.base.supplier.SettableMonotonicObservableSupplier;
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

    private static final int[] COLOR_NAME_RES = new int[] {
        R.string.brave_profiles_color_blue,
        R.string.brave_profiles_color_purple,
        R.string.brave_profiles_color_emerald,
        R.string.brave_profiles_color_orange,
        R.string.brave_profiles_color_rose
    };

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

    /**
     * Preference row that draws a colored border around the currently active profile.
     */
    private static class ProfileItemPreference extends ChromeBasePreference {
        private final boolean mIsActive;
        private final int mProfileColor;

        ProfileItemPreference(Context context, boolean isActive, int profileColor) {
            super(context);
            mIsActive = isActive;
            mProfileColor = profileColor;
        }

        @Override
        public void onBindViewHolder(PreferenceViewHolder holder) {
            super.onBindViewHolder(holder);
            View itemView = holder.itemView;
            float density = itemView.getResources().getDisplayMetrics().density;
            if (mIsActive) {
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.RECTANGLE);
                bg.setCornerRadius(12f * density);
                bg.setColor(ColorUtils.setAlphaComponent(mProfileColor, 26));
                bg.setStroke((int) (2.5f * density), mProfileColor);
                itemView.setBackground(bg);

                ViewGroup.LayoutParams lp = itemView.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    int hMargin = (int) (10f * density);
                    int vMargin = (int) (4f * density);
                    ((ViewGroup.MarginLayoutParams) lp).setMargins(hMargin, vMargin, hMargin, vMargin);
                    itemView.setLayoutParams(lp);
                }
            } else {
                TypedValue outValue = new TypedValue();
                itemView.getContext().getTheme().resolveAttribute(
                        android.R.attr.selectableItemBackground, outValue, true);
                itemView.setBackgroundResource(outValue.resourceId);

                ViewGroup.LayoutParams lp = itemView.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ((ViewGroup.MarginLayoutParams) lp).setMargins(0, 0, 0, 0);
                    itemView.setLayoutParams(lp);
                }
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
    public MonotonicObservableSupplier<String> getPageTitle() {
        return mPageTitle;
    }

    private String getLocalizedProfileName(BraveProfileInfo profile) {
        if (profile.isDefault() && "Personal".equals(profile.getName())) {
            return getString(R.string.brave_profiles_default_name);
        }
        return profile.getName();
    }

    private String getColorName(int colorIndex) {
        if (colorIndex >= 0 && colorIndex < COLOR_NAME_RES.length) {
            return getString(COLOR_NAME_RES[colorIndex]);
        }
        return getString(COLOR_NAME_RES[0]);
    }

    private Drawable createProfileColorIcon(Context context, int profileColor) {
        float density = context.getResources().getDisplayMetrics().density;
        int size = (int) (36f * density);
        int inset = (int) (7f * density);

        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(profileColor);
        circle.setSize(size, size);

        Drawable icon = AppCompatResources.getDrawable(context, R.drawable.ic_profile_switcher);
        if (icon == null) {
            return circle;
        }
        Drawable tinted = DrawableCompat.wrap(icon.mutate());
        DrawableCompat.setTint(tinted, Color.WHITE);

        LayerDrawable layer = new LayerDrawable(new Drawable[] {circle, tinted});
        layer.setLayerInset(1, inset, inset, inset, inset);
        return layer;
    }

    private void refreshProfilesList() {
        Context context = getContext();
        if (context == null || mProfilesCategory == null) return;

        BraveMultiProfileManager manager = BraveMultiProfileManager.getInstance();
        mProfilesCategory.removeAll();

        List<BraveProfileInfo> profiles = manager.getProfiles();
        for (BraveProfileInfo profile : profiles) {
            int profileColor = profile.getAvatarColor();
            ProfileItemPreference pref =
                    new ProfileItemPreference(context, profile.isCurrent(), profileColor);
            pref.setKey("profile_item_" + profile.getId());
            pref.setIcon(createProfileColorIcon(context, profileColor));

            String displayName = getLocalizedProfileName(profile);
            if (profile.isCurrent()) {
                displayName = displayName + " (" + getString(R.string.brave_profiles_current_badge) + ")";
            }
            pref.setTitle(displayName);

            String colorName = getColorName(profile.getAvatarColorIndex());
            pref.setSummary(
                    getString(
                            R.string.brave_profiles_storage_summary,
                            profile.getProfileDir(),
                            colorName));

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
