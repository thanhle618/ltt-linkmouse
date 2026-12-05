package vn.ltt.linkmouse;

/** Khóa và giá trị mặc định cho cài đặt chuột cảm ứng. */
final class PadSettings {
    static final String ORIENT = "pad_orient", BRIGHT_LOW = "pad_bright_low", BRIGHT = "pad_bright", KEEP_ON = "pad_keep_on", IMMERSIVE = "pad_immersive",
            HINTS = "pad_hints", BORDER = "pad_border", IGNORE_BACK = "pad_ignore_back", PIN_SCREEN = "pad_pin_screen", EDGE_BLOCK = "pad_edge_block",
            CONFIRM_EXIT = "pad_confirm_exit", ACCEL = "pad_accel", TAP_CLICK = "pad_tap_click", TAP_DRAG = "pad_tap_drag", TWO_SCROLL = "pad_two_scroll",
            EDGE_SCROLL = "pad_edge_scroll", SCROLL_SPEED = "pad_scroll_speed", SHOW_BTN = "pad_show_btn", BTN_SIZE = "pad_btn_size", BTN_POS = "pad_btn_pos",
            SWAP = "pad_swap", MID_BTN = "pad_mid_btn", TWO_TAP = "pad_two_tap", HAPTIC = "pad_haptic", RECONNECT = "pad_reconnect", TOP_BAR = "pad_top_bar";

    private final Prefs p;

    PadSettings(Prefs p) { this.p = p; }

    int orient() { return p.num(ORIENT, 0); }
    boolean brightLow() { return p.bool(BRIGHT_LOW, true); }
    int bright() { return p.num(BRIGHT, 1); }
    boolean keepOn() { return p.bool(KEEP_ON, true); }
    boolean immersive() { return p.bool(IMMERSIVE, true); }
    boolean hints() { return p.bool(HINTS, true); }
    boolean border() { return p.bool(BORDER, true); }
    boolean ignoreBack() { return p.bool(IGNORE_BACK, true); }
    boolean pinScreen() { return p.bool(PIN_SCREEN, false); }
    boolean edgeBlock() { return p.bool(EDGE_BLOCK, true); }
    boolean confirmExit() { return p.bool(CONFIRM_EXIT, false); }
    int sensitivity() { return p.padSensitivity(); }
    int accel() { return p.num(ACCEL, 10); }
    boolean tapClick() { return p.bool(TAP_CLICK, true); }
    boolean tapDrag() { return p.bool(TAP_DRAG, true); }
    boolean twoScroll() { return p.bool(TWO_SCROLL, true); }
    boolean edgeScroll() { return p.bool(EDGE_SCROLL, false); }
    boolean natural() { return p.naturalScroll(); }
    int scrollSpeed() { return p.num(SCROLL_SPEED, 10); }
    boolean showButtons() { return p.bool(SHOW_BTN, true); }
    int buttonSize() { return p.num(BTN_SIZE, 1); }
    int buttonPos() { return p.num(BTN_POS, 0); }
    boolean swap() { return p.bool(SWAP, false); }
    boolean middle() { return p.bool(MID_BTN, false); }
    boolean twoTap() { return p.bool(TWO_TAP, true); }
    boolean haptic() { return p.bool(HAPTIC, true); }
    boolean reconnect() { return p.bool(RECONNECT, true); }
    boolean topBar() { return p.bool(TOP_BAR, true); }
}
