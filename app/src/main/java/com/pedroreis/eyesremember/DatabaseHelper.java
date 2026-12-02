package com.pedroreis.eyesremember;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

public class DatabaseHelper extends SQLiteOpenHelper {

    private static final String DATABASE_NAME = "ColiriosDB";
    private static final int DATABASE_VERSION = 1;
    private static final String TABLE_DOSES = "doses";

    private static final String COL_ID = "id";
    private static final String COL_NOME = "nome";
    private static final String COL_OBS = "obs";
    private static final String COL_TIME_MILLIS = "time_millis";
    private static final String COL_TAKEN = "taken";

    public DatabaseHelper(Context context) {
        super(context, DATABASE_NAME, null, DATABASE_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        String createTable = "CREATE TABLE " + TABLE_DOSES + " (" +
                COL_ID + " INTEGER PRIMARY KEY AUTOINCREMENT, " +
                COL_NOME + " TEXT, " +
                COL_OBS + " TEXT, " +
                COL_TIME_MILLIS + " LONG, " +
                COL_TAKEN + " INTEGER)";
        db.execSQL(createTable);
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        db.execSQL("DROP TABLE IF EXISTS " + TABLE_DOSES);
        onCreate(db);
    }

    public void gerarCronogramaCompleto(Calendar dataCirurgia, String olhoSelecionado) {
        SQLiteDatabase db = this.getWritableDatabase();
        db.execSQL("DELETE FROM " + TABLE_DOSES);

        // 1. ACULAR-LS (Horários Cheios)
        inserirCiclo(db, dataCirurgia, "ACULAR-LS", olhoSelecionado, -1, 15, new int[]{7, 12, 17, 22}, new int[]{0, 0, 0, 0});
        inserirCiclo(db, dataCirurgia, "ACULAR-LS", "Fase 2 - " + olhoSelecionado, 16, 30, new int[]{7, 15, 23}, new int[]{0, 0, 0});

        // 2. FACOBA (10 min depois)
        inserirCiclo(db, dataCirurgia, "FACOBA", olhoSelecionado, -1, 15, new int[]{7, 12, 17, 22}, new int[]{10, 10, 10, 10});

        // 3. THEALOZ DUO (20 min depois)
        inserirCiclo(db, dataCirurgia, "THEALOZ DUO", "GELADEIRA! Ambos os olhos", -1, 60, new int[]{7, 12, 17, 22}, new int[]{20, 20, 20, 20});

        // 4. MAXIDEX
        inserirCiclo(db, dataCirurgia, "MAXIDEX", "Fase 1 - " + olhoSelecionado, 16, 30, new int[]{7, 15, 23}, new int[]{10, 10, 10});
        inserirCiclo(db, dataCirurgia, "MAXIDEX", "Fase 2 - " + olhoSelecionado, 31, 50, new int[]{22}, new int[]{30});

        // 5. LATANOPROSTA (Noite)
        inserirCiclo(db, dataCirurgia, "LATANOPROSTA", "1 gota à noite", -1, 60, new int[]{20}, new int[]{40});

        db.close();
    }

    private void inserirCiclo(SQLiteDatabase db, Calendar dataCirurgia, String nome, String obs, int diaInicio, int diaFim, int[] horas, int[] minutos) {
        for (int i = diaInicio; i <= diaFim; i++) {
            for (int j = 0; j < horas.length; j++) {
                Calendar dataDose = (Calendar) dataCirurgia.clone();
                dataDose.add(Calendar.DAY_OF_YEAR, i);
                dataDose.set(Calendar.HOUR_OF_DAY, horas[j]);
                dataDose.set(Calendar.MINUTE, j < minutos.length ? minutos[j] : minutos[0]);
                dataDose.set(Calendar.SECOND, 0);
                dataDose.set(Calendar.MILLISECOND, 0);

                ContentValues values = new ContentValues();
                values.put(COL_NOME, nome);
                values.put(COL_OBS, obs);
                values.put(COL_TIME_MILLIS, dataDose.getTimeInMillis());
                values.put(COL_TAKEN, 0);

                db.insert(TABLE_DOSES, null, values);
            }
        }
    }

    public void atualizarHorarioGlobal(String nome, int horaOriginal, int minutoOriginal, int novaHora, int novoMinuto) {
        SQLiteDatabase db = this.getWritableDatabase();
        List<Dose> todas = getAllDoses();
        
        for (Dose d : todas) {
            if (d.nome.equals(nome)) {
                Calendar cal = Calendar.getInstance();
                cal.setTimeInMillis(d.timeMillis);
                if (cal.get(Calendar.HOUR_OF_DAY) == horaOriginal && cal.get(Calendar.MINUTE) == minutoOriginal) {
                    cal.set(Calendar.HOUR_OF_DAY, novaHora);
                    cal.set(Calendar.MINUTE, novoMinuto);
                    
                    ContentValues v = new ContentValues();
                    v.put(COL_TIME_MILLIS, cal.getTimeInMillis());
                    db.update(TABLE_DOSES, v, COL_ID + " = ?", new String[]{String.valueOf(d.id)});
                }
            }
        }
        db.close();
    }

    public List<Dose> getAllDoses() {
        List<Dose> lista = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();
        Cursor cursor = db.query(TABLE_DOSES, null, null, null, null, null, "time_millis ASC");

        if (cursor.moveToFirst()) {
            do {
                int id = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ID));
                String nome = cursor.getString(cursor.getColumnIndexOrThrow(COL_NOME));
                String obs = cursor.getString(cursor.getColumnIndexOrThrow(COL_OBS));
                long time = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TIME_MILLIS));
                int taken = cursor.getInt(cursor.getColumnIndexOrThrow(COL_TAKEN));
                lista.add(new Dose(id, nome, obs, time, taken == 1));
            } while (cursor.moveToNext());
        }
        cursor.close();
        return lista;
    }

    public List<Dose> getDosesDoDia(Calendar dataDesejada) {
        List<Dose> lista = new ArrayList<>();
        SQLiteDatabase db = this.getReadableDatabase();

        Calendar cal = (Calendar) dataDesejada.clone();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        long inicio = cal.getTimeInMillis();

        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        long fim = cal.getTimeInMillis();

        Cursor cursor = db.query(TABLE_DOSES, null,
                "time_millis BETWEEN ? AND ?",
                new String[]{String.valueOf(inicio), String.valueOf(fim)},
                null, null, "time_millis ASC");

        if (cursor.moveToFirst()) {
            do {
                int id = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ID));
                String nome = cursor.getString(cursor.getColumnIndexOrThrow(COL_NOME));
                String obs = cursor.getString(cursor.getColumnIndexOrThrow(COL_OBS));
                long time = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TIME_MILLIS));
                int taken = cursor.getInt(cursor.getColumnIndexOrThrow(COL_TAKEN));
                lista.add(new Dose(id, nome, obs, time, taken == 1));
            } while (cursor.moveToNext());
        }
        cursor.close();
        db.close();
        return lista;
    }

    public void setDoseFeita(int id, boolean feita) {
        SQLiteDatabase db = this.getWritableDatabase();
        ContentValues values = new ContentValues();
        values.put(COL_TAKEN, feita ? 1 : 0);
        db.update(TABLE_DOSES, values, COL_ID + " = ?", new String[]{String.valueOf(id)});
        db.close();
    }
}