package com.paisasync.android.ui;

import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.AppBarConfiguration;
import androidx.navigation.ui.NavigationUI;
import com.paisasync.android.R;
import com.paisasync.android.databinding.ActivityMainBinding;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Single-activity host with Quiet Money toolbar and 5-tab bottom navigation. */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;
    private NavController navController;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        configureEdgeToEdgeInsets();

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.navHostFragment);
        if (navHostFragment == null) {
            return;
        }
        navController = navHostFragment.getNavController();

        Set<Integer> topLevelDestinations = new HashSet<>(Arrays.asList(
                R.id.overviewFragment,
                R.id.transactionsFragment,
                R.id.accountsFragment,
                R.id.budgetsFragment,
                R.id.analyticsFragment
        ));
        AppBarConfiguration appBarConfiguration = new AppBarConfiguration.Builder(topLevelDestinations).build();

        NavigationUI.setupWithNavController(binding.topAppBar, navController, appBarConfiguration);
        NavigationUI.setupWithNavController(binding.bottomNav, navController);
        binding.bottomNav.setOnItemReselectedListener(item ->
                handleBottomNavReselected(navController, item));

        binding.topAppBar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.settingsFragment) {
                NavDestination current = navController.getCurrentDestination();
                if (current != null && current.getId() == R.id.settingsFragment) {
                    return true;
                }
                if (navController.popBackStack(R.id.settingsFragment, false)) {
                    return true;
                }
                NavOptions options = new NavOptions.Builder()
                        .setLaunchSingleTop(true)
                        .build();
                navController.navigate(R.id.settingsFragment, null, options);
                return true;
            }
            return false;
        });

        navController.addOnDestinationChangedListener((controller, destination, arguments) ->
                syncNavigationChrome(destination));

        syncNavigationChrome(navController.getCurrentDestination());
    }

    private void configureEdgeToEdgeInsets() {
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        WindowInsetsControllerCompat controller =
                new WindowInsetsControllerCompat(getWindow(), getWindow().getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        final int baseBottomNavMarginPx = Math.round(80f * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            binding.appBarLayout.setPadding(bars.left, bars.top, bars.right, 0);
            binding.bottomNav.setPadding(bars.left, 0, bars.right, bars.bottom);

            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) binding.navHostFragment.getLayoutParams();
            lp.leftMargin = bars.left;
            lp.rightMargin = bars.right;
            lp.bottomMargin = baseBottomNavMarginPx + bars.bottom;
            binding.navHostFragment.setLayoutParams(lp);
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(binding.getRoot());
    }

    @Override
    protected void onRestoreInstanceState(@NonNull Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (navController != null) {
            syncNavigationChrome(navController.getCurrentDestination());
        }
    }

    private void syncNavigationChrome(@Nullable NavDestination destination) {
        if (binding == null || destination == null) {
            return;
        }
        if (destination.getLabel() != null) {
            binding.topAppBar.setTitle(destination.getLabel());
        }
        int subtitleRes = resolveSubtitleRes(destination.getId());
        binding.topAppBar.setSubtitle(subtitleRes != 0 ? getString(subtitleRes) : null);
        syncBottomNavigationSelection(binding.bottomNav.getMenu(), destination.getId());
    }

    static int resolveSubtitleRes(int destinationId) {
        if (destinationId == R.id.overviewFragment) {
            return R.string.subtitle_overview;
        }
        if (destinationId == R.id.transactionsFragment) {
            return R.string.subtitle_transactions;
        }
        if (destinationId == R.id.accountsFragment) {
            return R.string.subtitle_accounts;
        }
        if (destinationId == R.id.budgetsFragment) {
            return R.string.subtitle_budgets;
        }
        if (destinationId == R.id.analyticsFragment) {
            return R.string.subtitle_analytics;
        }
        if (destinationId == R.id.settingsFragment) {
            return R.string.subtitle_settings;
        }
        if (destinationId == R.id.categoriesFragment) {
            return R.string.subtitle_categories;
        }
        if (destinationId == R.id.helpFaqFragment) {
            return R.string.subtitle_help_faq;
        }
        if (destinationId == R.id.aboutFragment) {
            return R.string.subtitle_about;
        }
        if (destinationId == R.id.exportDataFragment) {
            return R.string.subtitle_export_data;
        }
        if (destinationId == R.id.restoreBackupFragment) {
            return R.string.subtitle_restore_backup;
        }
        if (destinationId == R.id.importCsvFragment) {
            return R.string.subtitle_import_csv;
        }
        return 0;
    }

    /**
     * Keeps bottom-navigation selection synchronized with the active destination.
     * For non-bottom-bar destinations (such as Settings), clears all checked states so
     * no tab appears falsely selected and every tab remains tappable.
     */
    static void syncBottomNavigationSelection(@NonNull Menu menu, int destinationId) {
        MenuItem matchingItem = menu.findItem(destinationId);
        if (matchingItem != null) {
            menu.setGroupCheckable(0, true, true);
            matchingItem.setChecked(true);
            return;
        }
        menu.setGroupCheckable(0, true, false);
        for (int i = 0; i < menu.size(); i++) {
            menu.getItem(i).setChecked(false);
        }
        menu.setGroupCheckable(0, true, true);
    }

    static boolean isSecondaryDestination(int destinationId) {
        return destinationId == R.id.settingsFragment
                || destinationId == R.id.categoriesFragment
                || destinationId == R.id.helpFaqFragment
                || destinationId == R.id.aboutFragment
                || destinationId == R.id.exportDataFragment
                || destinationId == R.id.restoreBackupFragment
                || destinationId == R.id.importCsvFragment;
    }

    /**
     * When on Settings or a Settings sub-screen, tapping the previously active bottom-nav tab
     * triggers reselection because BottomNavigationView retains its internal selectedItemId;
     * pop back to that tab (or navigate to it) while preserving normal no-op reselection on top-level tabs.
     */
    static boolean handleBottomNavReselected(@NonNull NavController navController, @NonNull MenuItem item) {
        NavDestination current = navController.getCurrentDestination();
        if (current == null || !isSecondaryDestination(current.getId())) {
            return false;
        }
        if (navController.popBackStack(item.getItemId(), false)) {
            return true;
        }
        return NavigationUI.onNavDestinationSelected(item, navController);
    }
}
