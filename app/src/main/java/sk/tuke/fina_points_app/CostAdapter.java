package sk.tuke.fina_points_app;

import android.annotation.SuppressLint;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Locale;

public class CostAdapter extends RecyclerView.Adapter<CostAdapter.VH> {

    public interface Listener {
        void onEditClick(CostRecord record);
        void onDeleteClick(CostRecord record);
    }

    private final List<CostRecord> list;
    private Listener listener;
    private int selectedPosition = -1;

    public CostAdapter(List<CostRecord> list) {
        this.list = list;
    }

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public void clearSelection() {
        selectedPosition = -1;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_cost, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, @SuppressLint("RecyclerView") int position) {
        CostRecord r = list.get(position);

        h.tvDate.setText(r.getDate() != null
                ? new SimpleDateFormat("d.M.yyyy", Locale.getDefault()).format(r.getDate().toDate())
                : "N/A");

        String text = r.getCategory() != null ? r.getCategory() : "N/A";
        if (r.getNote() != null && !r.getNote().isEmpty()) text += " · " + r.getNote();
        h.tvCategory.setText(text);

        h.tvAmount.setText(String.format(Locale.getDefault(), "%.2f €", r.getAmount()));

        if (position == selectedPosition) {
            h.itemRoot.setBackgroundColor(Color.WHITE);
            h.itemRoot.setTranslationZ(30f);
            h.llActions.setVisibility(View.VISIBLE);
        } else {
            h.itemRoot.setTranslationZ(0f);
            h.llActions.setVisibility(View.GONE);
            h.itemRoot.setBackgroundColor(ContextCompat.getColor(
                    h.itemView.getContext(), R.color.light_background));
        }

        h.itemView.setOnClickListener(v -> {
            selectedPosition = (selectedPosition == position) ? -1 : position;
            notifyDataSetChanged();
        });
        h.btnEdit.setOnClickListener(v -> {
            if (listener != null) listener.onEditClick(r);
        });
        h.btnDelete.setOnClickListener(v -> {
            if (listener != null) listener.onDeleteClick(r);
        });
    }

    @Override
    public int getItemCount() {
        return list.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        final TextView tvDate, tvCategory, tvAmount;
        final LinearLayout llActions;
        final ImageButton btnEdit, btnDelete;
        final View itemRoot;

        VH(View itemView) {
            super(itemView);
            itemRoot = itemView;
            tvDate = itemView.findViewById(R.id.tvDate);
            tvCategory = itemView.findViewById(R.id.tvCategory);
            tvAmount = itemView.findViewById(R.id.tvAmount);
            llActions = itemView.findViewById(R.id.llActions);
            btnEdit = itemView.findViewById(R.id.btnEdit);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }
}