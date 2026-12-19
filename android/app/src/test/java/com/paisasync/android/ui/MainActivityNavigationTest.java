package com.paisasync.android.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.view.Menu;
import android.view.MenuItem;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import com.paisasync.android.R;
import org.junit.Before;
import org.junit.Test;

public class MainActivityNavigationTest {

    private Menu menu;
    private MenuItem overviewItem;
    private MenuItem transactionsItem;
    private MenuItem accountsItem;
    private MenuItem budgetsItem;
    private MenuItem analyticsItem;

    @Before
    public void setUp() {
        menu = mock(Menu.class);
        overviewItem = mock(MenuItem.class);
        transactionsItem = mock(MenuItem.class);
        accountsItem = mock(MenuItem.class);
        budgetsItem = mock(MenuItem.class);
        analyticsItem = mock(MenuItem.class);

        when(menu.size()).thenReturn(5);
        when(menu.getItem(0)).thenReturn(overviewItem);
        when(menu.getItem(1)).thenReturn(transactionsItem);
        when(menu.getItem(2)).thenReturn(accountsItem);
        when(menu.getItem(3)).thenReturn(budgetsItem);
        when(menu.getItem(4)).thenReturn(analyticsItem);

        when(menu.findItem(R.id.overviewFragment)).thenReturn(overviewItem);
        when(menu.findItem(R.id.transactionsFragment)).thenReturn(transactionsItem);
        when(menu.findItem(R.id.accountsFragment)).thenReturn(accountsItem);
        when(menu.findItem(R.id.budgetsFragment)).thenReturn(budgetsItem);
        when(menu.findItem(R.id.analyticsFragment)).thenReturn(analyticsItem);
        when(menu.findItem(R.id.settingsFragment)).thenReturn(null);
    }

    @Test
    public void topLevelDestinationsCheckMatchingBottomNavItem() {
        int[] ids = {
                R.id.overviewFragment,
                R.id.transactionsFragment,
                R.id.accountsFragment,
                R.id.budgetsFragment,
                R.id.analyticsFragment
        };
        MenuItem[] items = {overviewItem, transactionsItem, accountsItem, budgetsItem, analyticsItem};

        for (int i = 0; i < ids.length; i++) {
            MainActivity.syncBottomNavigationSelection(menu, ids[i]);
            verify(items[i]).setChecked(true);
        }
    }

    @Test
    public void settingsDestinationClearsAllBottomNavSelections() {
        MainActivity.syncBottomNavigationSelection(menu, R.id.settingsFragment);

        verify(menu).setGroupCheckable(0, true, false);
        verify(overviewItem).setChecked(false);
        verify(transactionsItem).setChecked(false);
        verify(accountsItem).setChecked(false);
        verify(budgetsItem).setChecked(false);
        verify(analyticsItem).setChecked(false);
        verify(menu).setGroupCheckable(0, true, true);
    }

    @Test
    public void reselectingOriginatingTabFromSettingsPopsBackToTab() {
        NavController navController = mock(NavController.class);
        NavDestination settingsDest = mock(NavDestination.class);
        when(settingsDest.getId()).thenReturn(R.id.settingsFragment);
        when(navController.getCurrentDestination()).thenReturn(settingsDest);
        when(analyticsItem.getItemId()).thenReturn(R.id.analyticsFragment);
        when(navController.popBackStack(R.id.analyticsFragment, false)).thenReturn(true);

        assertTrue(MainActivity.handleBottomNavReselected(navController, analyticsItem));
        verify(navController).popBackStack(R.id.analyticsFragment, false);
    }

    @Test
    public void reselectingTabOutsideSettingsPreservesDefaultNoOp() {
        NavController navController = mock(NavController.class);
        NavDestination analyticsDest = mock(NavDestination.class);
        when(analyticsDest.getId()).thenReturn(R.id.analyticsFragment);
        when(navController.getCurrentDestination()).thenReturn(analyticsDest);
        when(analyticsItem.getItemId()).thenReturn(R.id.analyticsFragment);

        assertFalse(MainActivity.handleBottomNavReselected(navController, analyticsItem));
        verify(navController, never()).popBackStack(R.id.analyticsFragment, false);
    }

    @Test
    public void resolveSubtitleResMapsAllSixDestinations() {
        assertEquals(R.string.subtitle_overview, MainActivity.resolveSubtitleRes(R.id.overviewFragment));
        assertEquals(R.string.subtitle_transactions, MainActivity.resolveSubtitleRes(R.id.transactionsFragment));
        assertEquals(R.string.subtitle_accounts, MainActivity.resolveSubtitleRes(R.id.accountsFragment));
        assertEquals(R.string.subtitle_budgets, MainActivity.resolveSubtitleRes(R.id.budgetsFragment));
        assertEquals(R.string.subtitle_analytics, MainActivity.resolveSubtitleRes(R.id.analyticsFragment));
        assertEquals(R.string.subtitle_settings, MainActivity.resolveSubtitleRes(R.id.settingsFragment));
        assertEquals(R.string.subtitle_categories, MainActivity.resolveSubtitleRes(R.id.categoriesFragment));
        assertEquals(R.string.subtitle_help_faq, MainActivity.resolveSubtitleRes(R.id.helpFaqFragment));
        assertEquals(R.string.subtitle_about, MainActivity.resolveSubtitleRes(R.id.aboutFragment));
        assertEquals(R.string.subtitle_export_data, MainActivity.resolveSubtitleRes(R.id.exportDataFragment));
        assertEquals(R.string.subtitle_restore_backup, MainActivity.resolveSubtitleRes(R.id.restoreBackupFragment));
        assertEquals(R.string.subtitle_import_csv, MainActivity.resolveSubtitleRes(R.id.importCsvFragment));
        assertEquals(0, MainActivity.resolveSubtitleRes(-1));
    }

    @Test
    public void settingsSubScreensClearBottomNavAndSupportReselectPop() {
        int[] subScreens = {
                R.id.categoriesFragment,
                R.id.helpFaqFragment,
                R.id.aboutFragment,
                R.id.exportDataFragment,
                R.id.restoreBackupFragment,
                R.id.importCsvFragment
        };
        for (int destId : subScreens) {
            when(menu.findItem(destId)).thenReturn(null);
            MainActivity.syncBottomNavigationSelection(menu, destId);
            assertTrue(MainActivity.isSecondaryDestination(destId));

            NavController navController = mock(NavController.class);
            NavDestination dest = mock(NavDestination.class);
            when(dest.getId()).thenReturn(destId);
            when(navController.getCurrentDestination()).thenReturn(dest);
            when(overviewItem.getItemId()).thenReturn(R.id.overviewFragment);
            when(navController.popBackStack(R.id.overviewFragment, false)).thenReturn(true);

            assertTrue(MainActivity.handleBottomNavReselected(navController, overviewItem));
            verify(navController).popBackStack(R.id.overviewFragment, false);
        }
    }
}
