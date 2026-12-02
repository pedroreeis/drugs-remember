package com.pedroreis.eyesremember;

import android.Manifest;
import android.app.AlarmManager;
import android.app.DatePickerDialog;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.RingtoneManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.ProgressBar;
import android.widget.RadioButton;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class MainActivity extends AppCompatActivity {

    private DatabaseHelper dbHelper;
    private RecyclerView recyclerView;
    private TextView txtTituloDia, txtResumoDia, txtDataExibida;
    private ProgressBar progressBar;
    private Button btnConfigurar, btnResetar;
    private final Calendar dataCirurgia = Calendar.getInstance();
    private final Calendar calendarVisualizacao = Calendar.getInstance();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        dbHelper = new DatabaseHelper(this);
        criarCanalNotificacao();

        txtTituloDia = findViewById(R.id.txtTituloDia);
        txtResumoDia = findViewById(R.id.txtResumoDia);
        txtDataExibida = findViewById(R.id.txtDataExibida);
        progressBar = findViewById(R.id.progressBarDia);
        btnConfigurar = findViewById(R.id.btnConfigurar);
        btnResetar = findViewById(R.id.btnResetar);
        recyclerView = findViewById(R.id.recyclerViewColirios);
        
        findViewById(R.id.btnDiaAnterior).setOnClickListener(v -> {
            calendarVisualizacao.add(Calendar.DAY_OF_YEAR, -1);
            carregarAgendaDoDia();
        });

        findViewById(R.id.btnProximoDia).setOnClickListener(v -> {
            calendarVisualizacao.add(Calendar.DAY_OF_YEAR, 1);
            carregarAgendaDoDia();
        });

        recyclerView.setLayoutManager(new LinearLayoutManager(this));

        verificarConfiguracao();
        pedirPermissoesIniciais();

        btnConfigurar.setOnClickListener(v -> escolherData());
        btnResetar.setOnClickListener(v -> confirmarReset());
    }

    private void pedirPermissoesIniciais() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 101);
            }
        }
    }

    private void verificarConfiguracao() {
        SharedPreferences prefs = getSharedPreferences("Prefs", MODE_PRIVATE);
        long ms = prefs.getLong("data_cirurgia", 0);

        if (ms == 0) {
            btnConfigurar.setVisibility(View.VISIBLE);
            btnResetar.setVisibility(View.GONE);
            if (txtTituloDia != null) txtTituloDia.setText("Bem-vindo!");
            recyclerView.setVisibility(View.GONE);
        } else {
            dataCirurgia.setTimeInMillis(ms);
            btnConfigurar.setVisibility(View.GONE);
            btnResetar.setVisibility(View.VISIBLE);
            recyclerView.setVisibility(View.VISIBLE);
            carregarAgendaDoDia();
        }
    }

    private void escolherData() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            AlarmManager am = (AlarmManager) getSystemService(Context.ALARM_SERVICE);
            if (am != null && !am.canScheduleExactAlarms()) {
                startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM));
                return;
            }
        }

        DatePickerDialog dpd = new DatePickerDialog(this, (view, year, month, day) -> {
            dataCirurgia.set(year, month, day, 0, 0, 0);
            dataCirurgia.set(Calendar.MILLISECOND, 0);
            
            RadioButton rbDireito = findViewById(R.id.rbDireito);
            String olho = (rbDireito != null && rbDireito.isChecked()) ? "Olho Direito" : "Olho Esquerdo";

            getSharedPreferences("Prefs", MODE_PRIVATE).edit()
                    .putLong("data_cirurgia", dataCirurgia.getTimeInMillis())
                    .putString("olho_operado", olho).apply();

            dbHelper.gerarCronogramaCompleto(dataCirurgia, olho);
            agendarNotificacoesProximosDias();
            verificarConfiguracao();
        }, dataCirurgia.get(Calendar.YEAR), dataCirurgia.get(Calendar.MONTH), dataCirurgia.get(Calendar.DAY_OF_MONTH));
        dpd.show();
    }

    private void confirmarReset() {
        new AlertDialog.Builder(this).setTitle("Resetar?").setMessage("Apagar tudo?")
                .setPositiveButton("Sim", (dialog, which) -> {
                    cancelarTodosAlarmes();
                    getSharedPreferences("Prefs", MODE_PRIVATE).edit().clear().apply();
                    dbHelper.getWritableDatabase().execSQL("DELETE FROM doses");
                    verificarConfiguracao();
                }).setNegativeButton("Não", null).show();
    }

    private void cancelarTodosAlarmes() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        List<Dose> todas = dbHelper.getAllDoses();
        for (Dose d : todas) {
            Intent intent = new Intent(this, AlarmReceiver.class);
            PendingIntent pi = PendingIntent.getBroadcast(this, d.id, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_NO_CREATE);
            if (pi != null) am.cancel(pi);
        }
    }

    private void carregarAgendaDoDia() {
        List<Dose> dosesHoje = dbHelper.getDosesDoDia(calendarVisualizacao);
        txtDataExibida.setText(new SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(calendarVisualizacao.getTime()));
        atualizarProgresso(dosesHoje);
        recyclerView.setAdapter(new DoseAdapter(dosesHoje));
    }

    private void atualizarProgresso(List<Dose> doses) {
        int total = doses.size();
        int feitos = 0;
        for (Dose d : doses) if (d.taken) feitos++;
        progressBar.setMax(total == 0 ? 1 : total);
        progressBar.setProgress(feitos);
        txtResumoDia.setText(feitos + " de " + total + " feitos hoje.");
    }

    private void agendarNotificacoesProximosDias() {
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        SharedPreferences prefs = getSharedPreferences("Prefs", MODE_PRIVATE);
        String olho = prefs.getString("olho_operado", "Olho");
        List<Dose> todas = dbHelper.getAllDoses();
        long agora = System.currentTimeMillis();
        long limiteSeteDias = agora + (7L * 24 * 60 * 60 * 1000);

        for (Dose d : todas) {
            if (d.timeMillis > agora && d.timeMillis < limiteSeteDias && !d.taken) {
                Intent intent = new Intent(this, AlarmReceiver.class);
                intent.putExtra("titulo", "HORA DO COLÍRIO");
                intent.putExtra("msg", d.nome + " - " + olho + " (" + d.obs + ")");
                intent.putExtra("id", d.id);

                PendingIntent pi = PendingIntent.getBroadcast(this, d.id, intent, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, d.timeMillis, pi);
                } else {
                    am.setExact(AlarmManager.RTC_WAKEUP, d.timeMillis, pi);
                }
            }
        }
    }

    private void criarCanalNotificacao() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel("COLIRIO_CHANNEL", "Lembretes Importantes", NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Alertas sonoros para aplicação de colírios");
            channel.enableVibration(true);
            channel.setBypassDnd(true);
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(channel);
        }
    }

    private void abrirAjusteHorario(Dose d) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(d.timeMillis);
        int hOrig = cal.get(Calendar.HOUR_OF_DAY);
        int mOrig = cal.get(Calendar.MINUTE);

        new TimePickerDialog(this, (view, hourOfDay, minute) -> {
            new AlertDialog.Builder(this)
                .setTitle("Ajuste Global")
                .setMessage("Deseja alterar este horário para TODOS os dias do cronograma?")
                .setPositiveButton("Sim, todos os dias", (dialog, which) -> {
                    dbHelper.atualizarHorarioGlobal(d.nome, hOrig, mOrig, hourOfDay, minute);
                    cancelarTodosAlarmes();
                    agendarNotificacoesProximosDias();
                    carregarAgendaDoDia();
                    Toast.makeText(this, "Horários atualizados!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancelar", null)
                .show();
        }, hOrig, mOrig, true).show();
    }

    class DoseAdapter extends RecyclerView.Adapter<DoseAdapter.DoseViewHolder> {
        List<Dose> lista;
        public DoseAdapter(List<Dose> lista) { this.lista = lista; }
        @NonNull @Override public DoseViewHolder onCreateViewHolder(@NonNull ViewGroup p, int t) {
            return new DoseViewHolder(LayoutInflater.from(p.getContext()).inflate(R.layout.item_dose, p, false));
        }
        @Override public void onBindViewHolder(@NonNull DoseViewHolder h, int pos) {
            Dose d = lista.get(pos);
            h.txtNome.setText(d.nome); h.txtObs.setText(d.obs);
            h.txtHora.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(d.timeMillis));
            h.chk.setOnCheckedChangeListener(null);
            h.chk.setChecked(d.taken);
            h.itemView.setAlpha(d.taken ? 0.5f : 1.0f);
            
            h.chk.setOnCheckedChangeListener((b, is) -> {
                dbHelper.setDoseFeita(d.id, is); d.taken = is;
                h.itemView.setAlpha(is ? 0.5f : 1.0f);
                atualizarProgresso(lista);
            });

            h.itemView.setOnClickListener(v -> abrirAjusteHorario(d));
        }
        @Override public int getItemCount() { return lista.size(); }
        class DoseViewHolder extends RecyclerView.ViewHolder {
            TextView txtNome, txtObs, txtHora; CheckBox chk;
            public DoseViewHolder(View v) {
                super(v);
                txtNome = v.findViewById(R.id.txtNomeRemedio); txtObs = v.findViewById(R.id.txtObs);
                txtHora = v.findViewById(R.id.txtHora); chk = v.findViewById(R.id.chkFeito);
            }
        }
    }
}