package sk.tuke.fina_points_app;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.text.TextUtils;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FirebaseFirestore;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CostEditActivity extends AppCompatActivity {

    public static final String EXTRA_SWIMMER_ID = "swimmerId";
    public static final String EXTRA_RECORD_ID = "recordId";

    public static final List<String> CATEGORIES = Arrays.asList(
            "klubové / členské", "štartovné", "cestovné", "vybavenie",
            "sústredenia", "strava a doplnky", "fyzioterapia", "iné");

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private CollectionReference recordsRef;
    private String recordId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            finish();
            return;
        }

        String swimmerId = getIntent().getStringExtra(EXTRA_SWIMMER_ID);
        recordId = getIntent().getStringExtra(EXTRA_RECORD_ID);

        DocumentReference userRef = db.collection("users").document(user.getUid());
        DocumentReference owner = (swimmerId != null && !swimmerId.isEmpty())
                ? userRef.collection("swimmers").document(swimmerId)
                : userRef;
        recordsRef = owner.collection("costRecords");

        setContentView(R.layout.activity_cost_edit);

        if (recordId == null) {
            initUi(null);
        } else {
            recordsRef.document(recordId).get()
                    .addOnSuccessListener(doc -> {
                        CostRecord r = doc.toObject(CostRecord.class);
                        if (r == null) {
                            Toast.makeText(this, "Záznam sa nenašiel", Toast.LENGTH_SHORT).show();
                            finish();
                            return;
                        }
                        r.setId(doc.getId());
                        initUi(r);
                    })
                    .addOnFailureListener(e -> {
                        Toast.makeText(this, "Chyba načítania: " + e.getMessage(),
                                Toast.LENGTH_LONG).show();
                        finish();
                    });
        }
    }

    private void initUi(final CostRecord existing) {
        TextView tvTitle = findViewById(R.id.tvTitle);
        final EditText etDate = findViewById(R.id.etDate);
        final Spinner spinnerCategory = findViewById(R.id.spinnerCategory);
        final EditText etAmount = findViewById(R.id.etAmount);
        final EditText etNote = findViewById(R.id.etNote);
        final MaterialButton btnSubmit = findViewById(R.id.btnSubmit);
        MaterialButton btnCancel = findViewById(R.id.btnCancel);

        ArrayAdapter<String> catAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, CATEGORIES);
        catAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerCategory.setAdapter(catAdapter);

        final SimpleDateFormat sdf = new SimpleDateFormat("dd.MM.yyyy", Locale.getDefault());
        sdf.setLenient(false);

        if (existing != null) {
            tvTitle.setText("Upraviť náklad");
            if (existing.getDate() != null) etDate.setText(sdf.format(existing.getDate().toDate()));
            int pos = catAdapter.getPosition(existing.getCategory());
            if (pos >= 0) spinnerCategory.setSelection(pos);
            etAmount.setText(String.format(Locale.US, "%.2f", existing.getAmount()));
            if (existing.getNote() != null) etNote.setText(existing.getNote());
        } else {
            etDate.setText(sdf.format(new Date()));
        }

        etDate.setOnClickListener(v -> {
            Calendar c = Calendar.getInstance();
            try {
                c.setTime(sdf.parse(etDate.getText().toString()));
            } catch (ParseException ignored) {}
            new DatePickerDialog(this, (dp, y, m, d) -> {
                Calendar sel = Calendar.getInstance();
                sel.set(y, m, d);
                etDate.setText(sdf.format(sel.getTime()));
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show();
        });

        btnCancel.setOnClickListener(v -> finish());

        btnSubmit.setOnClickListener(v -> {
            String dateStr = etDate.getText().toString().trim();
            String amountStr = etAmount.getText().toString().trim().replace(',', '.');

            if (TextUtils.isEmpty(dateStr) || TextUtils.isEmpty(amountStr)) {
                Toast.makeText(this, "Vyplň dátum a sumu.", Toast.LENGTH_SHORT).show();
                return;
            }

            Date date;
            try {
                date = sdf.parse(dateStr);
            } catch (ParseException e) {
                Toast.makeText(this, "Neplatný dátum (dd.MM.yyyy).", Toast.LENGTH_SHORT).show();
                return;
            }

            double amount;
            try {
                amount = Double.parseDouble(amountStr);
            } catch (NumberFormatException e) {
                Toast.makeText(this, "Neplatná suma.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (amount <= 0 || amount > 100000) {
                Toast.makeText(this, "Suma musí byť 0,01 – 100 000 €.", Toast.LENGTH_SHORT).show();
                return;
            }
            amount = Math.round(amount * 100) / 100.0;

            String note = etNote.getText().toString().trim();
            CostRecord rec = new CostRecord(new Timestamp(date), amount,
                    spinnerCategory.getSelectedItem().toString(), note.isEmpty() ? null : note);

            btnSubmit.setEnabled(false);
            if (existing == null) {
                recordsRef.add(rec)
                        .addOnSuccessListener(r -> onSaved("Náklad uložený"))
                        .addOnFailureListener(e -> onSaveFailed(btnSubmit, e));
            } else {
                recordsRef.document(existing.getId()).set(rec)
                        .addOnSuccessListener(r -> onSaved("Náklad upravený"))
                        .addOnFailureListener(e -> onSaveFailed(btnSubmit, e));
            }
        });
    }

    private void onSaved(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    private void onSaveFailed(MaterialButton btn, Exception e) {
        btn.setEnabled(true);
        Toast.makeText(this, "Chyba: " + e.getMessage(), Toast.LENGTH_LONG).show();
    }
}