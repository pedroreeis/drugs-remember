package com.pedroreis.eyesremember;

public class Dose {
    public int id;
    public String nome;
    public String obs;
    public long timeMillis;
    public boolean taken;

    public Dose(int id, String nome, String obs, long timeMillis, boolean taken) {
        this.id = id;
        this.nome = nome;
        this.obs = obs;
        this.timeMillis = timeMillis;
        this.taken = taken;
    }
}