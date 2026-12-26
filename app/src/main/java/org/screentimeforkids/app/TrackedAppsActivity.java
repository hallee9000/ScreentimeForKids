package org.screentimeforkids.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class TrackedAppsActivity extends Activity {

    private static final int REQUEST_USAGE_ACCESS = 2001;

    private PreferencesManager preferencesManager;
    private ListView listView;
    private TrackedAppsAdapter adapter;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_tracked_apps);

        preferencesManager = new PreferencesManager(this);
        listView = findViewById(R.id.list_tracked_apps);
        // 让列表项可获得焦点，便于遥控器 D-pad 上下选择、确认键勾选
        listView.setItemsCanFocus(true);

        List<RowItem> rows = buildRowItems();
        adapter = new TrackedAppsAdapter(rows);
        listView.setAdapter(adapter);
        listView.setSelection(0);
        listView.post(() -> listView.requestFocus());

        findViewById(R.id.btn_save).setOnClickListener(v -> saveAndFinish());
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_USAGE_ACCESS) {
            if (ForegroundAppHelper.canDetectApps(this)) {
                saveSelectionAndFinish();
            } else {
                Toast.makeText(this, R.string.usage_permission, Toast.LENGTH_LONG).show();
            }
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    private List<RowItem> buildRowItems() {
        List<RowItem> rows = new ArrayList<>();
        rows.add(new RowItem(true, null, getString(R.string.select_all), null));

        PackageManager pm = getPackageManager();
        Set<String> seen = new HashSet<>();
        seen.add(getPackageName());
        for (String category : new String[]{Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent launch = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo result : pm.queryIntentActivities(launch, 0)) {
                ApplicationInfo info = result.activityInfo.applicationInfo;
                if (seen.add(info.packageName)) {
                    rows.add(new RowItem(false, info.packageName, info.loadLabel(pm).toString(), info));
                }
            }
        }
        return rows;
    }

    private void saveAndFinish() {
        boolean trackAll = adapter.isTrackAllSelected();
        Set<String> selected = adapter.getSelectedPackages();

        if (!trackAll && !selected.isEmpty() && !ForegroundAppHelper.canDetectApps(this)) {
            Intent intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            try {
                startActivityForResult(intent, REQUEST_USAGE_ACCESS);
            } catch (Exception e) {
                Toast.makeText(this, R.string.usage_permission, Toast.LENGTH_LONG).show();
            }
            return;
        }
        saveSelectionAndFinish();
    }

    private void saveSelectionAndFinish() {
        boolean trackAll = adapter.isTrackAllSelected();
        Set<String> selected = adapter.getSelectedPackages();
        if (trackAll || selected.isEmpty()) {
            preferencesManager.setTrackedAppPackages(new HashSet<>());
        } else {
            preferencesManager.setTrackedAppPackages(selected);
        }
        String message = trackAll || selected.isEmpty() ? getString(R.string.saved_all)
                : getResources().getQuantityString(R.plurals.saved_selected, selected.size(), selected.size());
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private static class RowItem {
        final boolean trackAll;
        final String packageName;
        final String label;
        final ApplicationInfo appInfo;

        RowItem(boolean trackAll, String packageName, String label, ApplicationInfo appInfo) {
            this.trackAll = trackAll;
            this.packageName = packageName;
            this.label = label;
            this.appInfo = appInfo;
        }
    }

    private class TrackedAppsAdapter extends BaseAdapter {
        private final List<RowItem> rows;
        private boolean trackAll = true;
        private final Set<String> selectedPackages = new HashSet<>();

        TrackedAppsAdapter(List<RowItem> rows) {
            this.rows = rows;
            trackAll = preferencesManager.getTrackedAppPackages().isEmpty();
            selectedPackages.addAll(preferencesManager.getTrackedAppPackages());
        }

        boolean isTrackAllSelected() {
            return trackAll;
        }

        Set<String> getSelectedPackages() {
            return new HashSet<>(selectedPackages);
        }

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public RowItem getItem(int position) {
            return rows.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            if (convertView == null) {
                convertView = LayoutInflater.from(TrackedAppsActivity.this).inflate(R.layout.item_tracked_app, parent, false);
            }
            RowItem item = getItem(position);
            CheckBox check = convertView.findViewById(R.id.check_tracked);
            ImageView icon = convertView.findViewById(R.id.icon_app);
            TextView label = convertView.findViewById(R.id.label_app);

            label.setText(item.label);
            if (item.trackAll) {
                icon.setVisibility(View.GONE);
                check.setChecked(trackAll);
                convertView.setOnClickListener(v -> {
                    trackAll = true;
                    selectedPackages.clear();
                    notifyDataSetChanged();
                });
            } else {
                icon.setVisibility(View.VISIBLE);
                try {
                    icon.setImageDrawable(getPackageManager().getApplicationIcon(item.appInfo));
                } catch (Exception e) {
                    icon.setVisibility(View.GONE);
                }
                boolean checked = selectedPackages.contains(item.packageName);
                check.setChecked(checked);
                convertView.setOnClickListener(v -> {
                    if (selectedPackages.contains(item.packageName)) {
                        selectedPackages.remove(item.packageName);
                    } else {
                        selectedPackages.add(item.packageName);
                    }
                    trackAll = selectedPackages.isEmpty();
                    notifyDataSetChanged();
                });
            }
            return convertView;
        }
    }
}
