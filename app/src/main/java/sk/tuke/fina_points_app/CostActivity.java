package sk.tuke.fina_points_app;

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.github.mikephil.charting.charts.BarChart;
import com.github.mikephil.charting.charts.PieChart;
import com.github.mikephil.charting.components.Legend;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.data.BarData;
import com.github.mikephil.charting.data.BarDataSet;
import com.github.mikephil.charting.data.BarEntry;
import com.github.mikephil.charting.data.PieData;
import com.github.mikephil.charting.data.PieDataSet;
import com.github.mikephil.charting.data.PieEntry;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.PercentFormatter;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;

public class CostActivity extends BaseActivity {

    private static final int[] PALETTE = {
            0xFF1F77B4, 0xFFFF7F0E, 0xFF2CA02C, 0xFFD62728,
            0xFF9467BD, 0xFF8C564B, 0xFFE377C2, 0xFF7F7F7F};

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private FirebaseUser user;
    private String role;
    private String selectedSwimmerId = null;

    private final List<CostRecord> allRecords = new ArrayList<>();   // všetky záznamy
    private final List<CostRecord> records = new ArrayList<>();      // filtrované (zoznam)
    private final List<String> swimmerIds = new ArrayList<>();
    private CostAdapter adapter;

    private LinearLayout llSwimmers;
    private Spinner spinnerSwimmers;
    private TextView tvPieTitle, tvBreakdown, tvMonthly;
    private MaterialButton btnAddCost;
    private RecyclerView recyclerView;
    private ScrollView scrollCharts;
    private PieChart pieChart;
    private BarChart barChart;

    private int cursorYm;              // rok * 12 + mesiac (0 – 11)
    private boolean showAll = false;
    private TextView tvMonthLabel, tvTotal, tvSelectedSwimmer;
    private MaterialButton btnPrevMonth, btnNextMonth, btnChangeSwimmer;
    private final List<String> swimmerNames = new ArrayList<>();

    private final ActivityResultLauncher<Intent> editLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK) loadRecords();
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            startActivity(new Intent(this, LoginActivity.class));
            finish();
            return;
        }

        inflateLayout(R.layout.activity_costs);

        llSwimmers = findViewById(R.id.llSwimmers);
        spinnerSwimmers = findViewById(R.id.spinnerSwimmers);
        tvPieTitle = findViewById(R.id.tvPieTitle);
        tvBreakdown = findViewById(R.id.tvBreakdown);
        tvMonthly = findViewById(R.id.tvMonthly);
        btnAddCost = findViewById(R.id.btnAddCost);
        scrollCharts = findViewById(R.id.scrollCharts);
        pieChart = findViewById(R.id.pieChart);
        barChart = findViewById(R.id.barChart);
        tvTotal = findViewById(R.id.tvTotal);
        tvSelectedSwimmer = findViewById(R.id.tvSelectedSwimmer);
        btnChangeSwimmer = findViewById(R.id.btnChangeSwimmer);

        btnChangeSwimmer.setOnClickListener(v -> {
            llSwimmers.setVisibility(View.VISIBLE);
            tvSelectedSwimmer.setVisibility(View.GONE);
            btnChangeSwimmer.setVisibility(View.GONE);
            spinnerSwimmers.setSelection(0);   // vymaže výber a údaje
        });

        recyclerView = findViewById(R.id.recyclerView);
        recyclerView.setLayoutManager(new LinearLayoutManager(this));
        adapter = new CostAdapter(records);
        recyclerView.setAdapter(adapter);

        adapter.setListener(new CostAdapter.Listener() {
            @Override
            public void onEditClick(CostRecord record) {
                openEditor(record);
            }

            @Override
            public void onDeleteClick(CostRecord record) {
                confirmDelete(record);
            }
        });

        // prepínač Zoznam / Grafy
        MaterialButtonToggleGroup toggleView = findViewById(R.id.toggleView);
        toggleView.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            boolean list = checkedId == R.id.btnViewList;
            recyclerView.setVisibility(list ? View.VISIBLE : View.GONE);
            scrollCharts.setVisibility(list ? View.GONE : View.VISIBLE);
        });

        tvMonthLabel = findViewById(R.id.tvMonthLabel);
        btnPrevMonth = findViewById(R.id.btnPrevMonth);
        btnNextMonth = findViewById(R.id.btnNextMonth);
        cursorYm = currentYm();

        btnPrevMonth.setOnClickListener(v -> { cursorYm--; applyFilter(); });
        btnNextMonth.setOnClickListener(v -> { cursorYm++; applyFilter(); });
        tvMonthLabel.setOnClickListener(v -> { showAll = !showAll; applyFilter(); });
        btnAddCost.setOnClickListener(v -> {
            if ("tréner".equalsIgnoreCase(role) && selectedSwimmerId == null) {
                Toast.makeText(this, "Najprv vyber plavca.", Toast.LENGTH_SHORT).show();
                return;
            }
            openEditor(null);
        });

        applyFilter();

        db.collection("users").document(user.getUid()).get()
                .addOnSuccessListener(doc -> {
                    role = doc.getString("role");
                    if ("tréner".equalsIgnoreCase(role)) {
                        llSwimmers.setVisibility(View.VISIBLE);
                        loadSwimmers();
                    } else {
                        loadRecords();
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Nepodarilo sa načítať profil", Toast.LENGTH_SHORT).show());
    }

    private CollectionReference recordsRef() {
        return ownerRef(db, user.getUid(), selectedSwimmerId).collection("costRecords");
    }

    private void loadSwimmers() {
        db.collection("users").document(user.getUid()).collection("swimmers").get()
                .addOnSuccessListener(snap -> {
                    List<String> names = new ArrayList<>();
                    names.add("— vyber plavca —");
                    swimmerIds.clear();
                    swimmerNames.clear();
                    for (DocumentSnapshot d : snap) {
                        names.add(d.getString("name"));
                        swimmerIds.add(d.getId());
                        swimmerNames.add(d.getString("name"));
                    }
                    ArrayAdapter<String> a = new ArrayAdapter<>(this,
                            android.R.layout.simple_spinner_item, names);
                    a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                    spinnerSwimmers.setAdapter(a);
                    spinnerSwimmers.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                        @Override
                        public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                            if (pos == 0) {
                                selectedSwimmerId = null;
                                allRecords.clear();
                                applyFilter();
                            } else {
                                selectedSwimmerId = swimmerIds.get(pos - 1);
                                tvSelectedSwimmer.setText("Plavec: " + swimmerNames.get(pos - 1));
                                llSwimmers.setVisibility(View.GONE);
                                tvSelectedSwimmer.setVisibility(View.VISIBLE);
                                btnChangeSwimmer.setVisibility(View.VISIBLE);
                                loadRecords();
                            }
                        }

                        @Override
                        public void onNothingSelected(AdapterView<?> p) {}
                    });
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Nepodarilo sa načítať plavcov", Toast.LENGTH_SHORT).show());
    }

    private void loadRecords() {
        recordsRef().orderBy("date", Query.Direction.DESCENDING).get()
                .addOnSuccessListener(snap -> {
                    allRecords.clear();
                    for (DocumentSnapshot d : snap) {
                        CostRecord r = d.toObject(CostRecord.class);
                        if (r != null) {
                            r.setId(d.getId());
                            allRecords.add(r);
                        }
                    }
                    applyFilter();
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, "Chyba načítania: " + e.getMessage(), Toast.LENGTH_LONG).show());
    }

    // ---------- obdobie a filter ----------

    private String monthKey(CostRecord r) {
        if (r.getDate() == null) return null;
        Calendar c = Calendar.getInstance();
        c.setTime(r.getDate().toDate());
        return String.format(Locale.US, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
    }

    private String monthLabel(String key) {
        int y = Integer.parseInt(key.substring(0, 4));
        int m = Integer.parseInt(key.substring(5, 7));
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, 1);
        String s = new SimpleDateFormat("LLLL yyyy", new Locale("sk", "SK")).format(c.getTime());
        return s.substring(0, 1).toUpperCase() + s.substring(1);
    }

    private String shortLabel(String key) {
        return key.substring(5, 7) + "/" + key.substring(2, 4);
    }

    private int currentYm() {
        Calendar c = Calendar.getInstance();
        return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH);
    }

    private String keyOf(int ym) {
        return String.format(Locale.US, "%04d-%02d", ym / 12, ym % 12 + 1);
    }

    private String currentKey() {
        return showAll ? null : keyOf(cursorYm);
    }

    private int ymOf(CostRecord r) {
        if (r.getDate() == null) return -1;
        Calendar c = Calendar.getInstance();
        c.setTime(r.getDate().toDate());
        return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH);
    }

    private void updateMonthNav() {
        int minYm = currentYm();
        int maxYm = currentYm();
        for (CostRecord r : allRecords) {
            int ym = ymOf(r);
            if (ym < 0) continue;
            minYm = Math.min(minYm, ym);
            maxYm = Math.max(maxYm, ym);
        }
        if (cursorYm < minYm) cursorYm = minYm;
        if (cursorYm > maxYm) cursorYm = maxYm;

        tvMonthLabel.setText(showAll ? "Všetky mesiace" : monthLabel(keyOf(cursorYm)));

        boolean prevOk = !showAll && cursorYm > minYm;
        boolean nextOk = !showAll && cursorYm < maxYm;
        btnPrevMonth.setEnabled(prevOk);
        btnPrevMonth.setAlpha(prevOk ? 1f : 0.3f);
        btnNextMonth.setEnabled(nextOk);
        btnNextMonth.setAlpha(nextOk ? 1f : 0.3f);
    }

    private String periodLabel() {
        return showAll ? "všetky mesiace" : monthLabel(keyOf(cursorYm));
    }

    private void applyFilter() {
        updateMonthNav();
        String key = currentKey();
        records.clear();
        for (CostRecord r : allRecords) {
            if (key == null || key.equals(monthKey(r))) {
                records.add(r);
            }
        }
        adapter.clearSelection();
        updateCharts();
    }

    // ---------- grafy ----------
    private void updateCharts() {
        // koláč podľa kategórií za vybrané obdobie
        Map<String, Double> byCat = new LinkedHashMap<>();
        for (String c : CostEditActivity.CATEGORIES) byCat.put(c, 0.0);
        double total = 0;
        for (CostRecord r : records) {
            String c = r.getCategory() != null ? r.getCategory() : "iné";
            Double prev = byCat.get(c);
            byCat.put(c, (prev != null ? prev : 0.0) + r.getAmount());
            total += r.getAmount();
        }

        tvTotal.setText(String.format(Locale.getDefault(), "Spolu: %.2f €", total));

        List<PieEntry> pieEntries = new ArrayList<>();
        List<Integer> colors = new ArrayList<>();
        android.text.SpannableStringBuilder breakdown = new android.text.SpannableStringBuilder();
        for (Map.Entry<String, Double> e : byCat.entrySet()) {
            if (e.getValue() <= 0) continue;
            pieEntries.add(new PieEntry(e.getValue().floatValue(), e.getKey()));
            int idx = CostEditActivity.CATEGORIES.indexOf(e.getKey());
            colors.add(idx >= 0 ? PALETTE[idx % PALETTE.length] : Color.GRAY);
            if (breakdown.length() > 0) breakdown.append("\n");
            int start = breakdown.length();
            breakdown.append("■");
            breakdown.setSpan(new android.text.style.ForegroundColorSpan(colors.get(colors.size() - 1)),
                    start, start + 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            breakdown.append(String.format(Locale.getDefault(), " %s: %.2f € (%.0f %%)",
                    e.getKey(), e.getValue(), 100 * e.getValue() / total));
        }

        tvPieTitle.setText("Výdavky podľa kategórií: " + periodLabel());
        tvBreakdown.setText(breakdown);

        if (pieEntries.isEmpty()) {
            pieChart.clear();
            pieChart.setNoDataText("V tomto období nie sú žiadne výdavky.");
            pieChart.invalidate();
        } else {
            PieDataSet ds = new PieDataSet(pieEntries, "");
            ds.setColors(colors);
            ds.setSliceSpace(2f);
            ds.setValueTextSize(12f);
            ds.setValueTextColor(Color.WHITE);
            ds.setValueFormatter(new PercentFormatter(pieChart));
            pieChart.setUsePercentValues(true);
            pieChart.setData(new PieData(ds));
            pieChart.setDrawEntryLabels(false);
            pieChart.getDescription().setEnabled(false);
            pieChart.setHoleRadius(45f);
            pieChart.getLegend().setEnabled(false);
            pieChart.invalidate();
        }

        // stĺpce: výdavky po mesiacoch (z celej histórie), súhrny
        Map<String, Double> byMonth = new TreeMap<>();
        Map<String, Integer> countByMonth = new TreeMap<>();
        for (CostRecord r : allRecords) {
            String k = monthKey(r);
            if (k == null) continue;
            byMonth.merge(k, r.getAmount(), Double::sum);
            countByMonth.merge(k, 1, Integer::sum);
        }

        List<String> keys = new ArrayList<>(byMonth.keySet());
        List<String> lastKeys = keys.subList(Math.max(0, keys.size() - 12), keys.size());

        List<BarEntry> barEntries = new ArrayList<>();
        List<String> barLabels = new ArrayList<>();
        for (int i = 0; i < lastKeys.size(); i++) {
            String k = lastKeys.get(i);
            barEntries.add(new BarEntry(i, byMonth.get(k).floatValue()));
            barLabels.add(shortLabel(k));
        }

        StringBuilder monthly = new StringBuilder();
        for (int i = keys.size() - 1; i >= 0; i--) {
            String k = keys.get(i);
            monthly.append(String.format(Locale.getDefault(), "%s: %.2f € (položky: %d)\n",
                    monthLabel(k), byMonth.get(k), countByMonth.get(k)));
        }
        tvMonthly.setText(monthly.toString().trim());

        if (barEntries.isEmpty()) {
            barChart.clear();
            barChart.setNoDataText("Zatiaľ nie sú žiadne výdavky.");
            barChart.invalidate();
        } else {
            BarDataSet bs = new BarDataSet(barEntries, "Výdavky (€)");
            bs.setColor(PALETTE[0]);
            bs.setValueTextSize(11f);
            bs.setValueFormatter(new ValueFormatter() {
                @Override
                public String getFormattedValue(float value) {
                    return String.format(Locale.getDefault(), "%.0f", value);
                }
            });
            BarData data = new BarData(bs);
            data.setBarWidth(0.6f);
            barChart.setData(data);

            XAxis x = barChart.getXAxis();
            x.setPosition(XAxis.XAxisPosition.BOTTOM);
            x.setGranularity(1f);
            x.setDrawGridLines(false);
            x.setValueFormatter(new IndexAxisValueFormatter(barLabels));
            x.setLabelCount(barLabels.size());

            barChart.getAxisRight().setEnabled(false);
            barChart.getAxisLeft().setAxisMinimum(0f);
            barChart.getDescription().setEnabled(false);
            barChart.getLegend().setEnabled(false);
            barChart.setFitBars(true);
            barChart.invalidate();
        }
    }

    // ---------- mazanie a editor ----------

    private void confirmDelete(CostRecord record) {
        new AlertDialog.Builder(this)
                .setTitle("Vymazať náklad?")
                .setPositiveButton("Vymazať", (d, w) ->
                        recordsRef().document(record.getId()).delete()
                                .addOnSuccessListener(x -> loadRecords())
                                .addOnFailureListener(e ->
                                        Toast.makeText(this, "Chyba: " + e.getMessage(),
                                                Toast.LENGTH_SHORT).show()))
                .setNegativeButton("Zrušiť", null)
                .show();
    }

    private void openEditor(CostRecord existing) {
        Intent i = new Intent(this, CostEditActivity.class);
        if (selectedSwimmerId != null) {
            i.putExtra(CostEditActivity.EXTRA_SWIMMER_ID, selectedSwimmerId);
        }
        if (existing != null) {
            i.putExtra(CostEditActivity.EXTRA_RECORD_ID, existing.getId());
        }
        editLauncher.launch(i);
    }
}