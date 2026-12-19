package com.paisasync.android.ui.settings;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import com.google.android.material.card.MaterialCardView;
import com.paisasync.android.R;
import com.paisasync.android.databinding.FragmentHelpFaqBinding;

/** Help & FAQ screen explaining PaisaSync financial rules and current workspace architecture. */
public class HelpFaqFragment extends Fragment {

    private static final String[][] FAQS = {
            {
                    "What does PaisaSync do?",
                    "PaisaSync tracks your INR accounts, transactions, monthly category budgets, and spending analytics using server-derived ledger totals."
            },
            {
                    "How do Income and Expense work?",
                    "Income increases your account balance and counts toward income analytics. Expense decreases your account balance, counts toward expense analytics, and counts toward category budgets."
            },
            {
                    "Why are Transfers not counted as income or expenses?",
                    "A Transfer moves money between two of your own accounts (subtracting from the source account and adding to the destination account). Because your net worth does not change, transfers are excluded from income, expense, and budget totals."
            },
            {
                    "Why is Loan Received excluded from income analytics?",
                    "Loan Received adds funds to your account balance so your available cash stays accurate, but borrowed money is not earned income and is excluded from income analytics and budget spending."
            },
            {
                    "How are account balances and opening balances calculated?",
                    "Each account starts with its opening balance and derives its live balance on the backend from all recorded Income, Expense, Transfer, and Loan Received transactions."
            },
            {
                    "How do budgets track spending?",
                    "Monthly budgets apply to expense categories only. Only Expense transactions in that category and month contribute to budget spending; Income, Transfers, and Loan Received are excluded."
            },
            {
                    "What happens when a category is archived?",
                    "Archiving hides a custom category from new transaction and budget selectors while keeping its name and icon intact on historical transactions, analytics, and existing budgets."
            },
            {
                    "How is my data stored right now?",
                    "This build connects to your configured PaisaSync backend with a single active workspace. Multi-user accounts, sign-in, automatic cloud backup, and cross-device sync are not enabled in this version."
            }
    };

    private FragmentHelpFaqBinding binding;

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentHelpFaqBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        Context ctx = requireContext();
        float density = getResources().getDisplayMetrics().density;
        int pad = Math.round(16 * density);
        int gap = Math.round(10 * density);

        for (String[] item : FAQS) {
            MaterialCardView card = new MaterialCardView(ctx);
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            cardParams.bottomMargin = gap;
            card.setLayoutParams(cardParams);
            card.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.ps_surface));
            card.setRadius(getResources().getDimension(R.dimen.ps_radius_lg));
            card.setCardElevation(0f);
            card.setStrokeColor(ContextCompat.getColor(ctx, R.color.ps_border));
            card.setStrokeWidth(Math.max(1, Math.round(1 * density)));

            LinearLayout body = new LinearLayout(ctx);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(pad, pad, pad, pad);

            TextView question = new TextView(ctx);
            question.setText(item[0]);
            question.setTextColor(ContextCompat.getColor(ctx, R.color.ps_foreground));
            question.setTextSize(15f);
            question.setTypeface(question.getTypeface(), android.graphics.Typeface.BOLD);

            TextView answer = new TextView(ctx);
            LinearLayout.LayoutParams ansParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
            );
            ansParams.topMargin = Math.round(6 * density);
            answer.setLayoutParams(ansParams);
            answer.setText(item[1]);
            answer.setTextColor(ContextCompat.getColor(ctx, R.color.ps_muted));
            answer.setTextSize(13f);
            answer.setLineSpacing(Math.round(3 * density), 1f);

            body.addView(question);
            body.addView(answer);
            card.addView(body);
            binding.faqContainer.addView(card);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
