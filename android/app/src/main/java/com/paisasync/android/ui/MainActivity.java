package com.paisasync.android.ui;

import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;
import com.paisasync.android.R;
import com.paisasync.android.databinding.ActivityMainBinding;

/** Single-activity host with Quiet Money toolbar and 5-tab bottom navigation. */
public class MainActivity extends AppCompatActivity {

    private ActivityMainBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.navHostFragment);
        if (navHostFragment == null) {
            return;
        }
        NavController navController = navHostFragment.getNavController();
        NavigationUI.setupWithNavController(binding.bottomNav, navController);

        binding.topAppBar.setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.settingsFragment) {
                NavDestination current = navController.getCurrentDestination();
                if (current == null || current.getId() != R.id.settingsFragment) {
                    NavOptions options = new NavOptions.Builder()
                            .setLaunchSingleTop(true)
                            .build();
                    navController.navigate(R.id.settingsFragment, null, options);
                }
                return true;
            }
            return false;
        });

        navController.addOnDestinationChangedListener((controller, destination, arguments) -> {
            if (destination.getLabel() != null) {
                binding.topAppBar.setTitle(destination.getLabel());
            }
        });
    }
}
