package com.paisasync.android.ui.common;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.paisasync.android.databinding.FragmentPlaceholderBinding;

/** Base scaffold placeholder fragment displaying screen title and target API route. */
public abstract class BasePlaceholderFragment extends Fragment {

    private FragmentPlaceholderBinding binding;

    protected abstract String screenTitle();

    protected abstract String targetEndpoint();

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentPlaceholderBinding.inflate(inflater, container, false);
        binding.placeholderTitle.setText(screenTitle());
        binding.placeholderEndpoint.setText(targetEndpoint());
        return binding.getRoot();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
