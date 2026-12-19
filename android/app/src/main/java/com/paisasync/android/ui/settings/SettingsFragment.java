package com.paisasync.android.ui.settings;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import com.paisasync.android.BuildConfig;
import com.paisasync.android.R;
import com.paisasync.android.databinding.FragmentSettingsBinding;

/** Consumer Settings hub providing navigation to Manage Categories, Help & FAQ, and About PaisaSync. */
public class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        String version = BuildConfig.VERSION_NAME;
        binding.tvAboutVersionSubtitle.setText("Version " + version + " · Open-source licenses");
        binding.tvSettingsFooter.setText("PaisaSync · Version " + version);

        binding.rowExportData.setOnClickListener(v -> navigateTo(R.id.exportDataFragment));
        binding.rowRestoreBackup.setOnClickListener(v -> navigateTo(R.id.restoreBackupFragment));
        binding.rowImportCsv.setOnClickListener(v -> navigateTo(R.id.importCsvFragment));
        binding.rowManageCategories.setOnClickListener(v -> navigateTo(R.id.categoriesFragment));
        binding.rowHelpFaq.setOnClickListener(v -> navigateTo(R.id.helpFaqFragment));
        binding.rowAboutPaisaSync.setOnClickListener(v -> navigateTo(R.id.aboutFragment));
    }

    private void navigateTo(int destinationId) {
        NavController navController = NavHostFragment.findNavController(this);
        if (navController.getCurrentDestination() != null
                && navController.getCurrentDestination().getId() == destinationId) {
            return;
        }
        NavOptions options = new NavOptions.Builder()
                .setLaunchSingleTop(true)
                .build();
        navController.navigate(destinationId, null, options);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
