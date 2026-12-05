package vn.ltt.linkmouse.core;

public final class Msg {
    public String type, machine, ip, text, auth;
    public int x, y, code, width, height, monitorCount;
    public boolean down;
    public long stamp;

    public Msg() { }

    public Msg(String type) { this.type = type; }
}
