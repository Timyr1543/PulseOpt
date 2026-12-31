package com.pulseopt.client;

public enum PulseOptTheme {
    ZENITH("ZENITH", 0xFF60A5FA, 0xFF2ED5C0, 0xFF172554, 0xFF1E3A8A, 0xCC111D3A),
    HYPERNOVA("HYPERNOVA", 0xFF38BDF8, 0xFFA855F7, 0xFF1E3A5F, 0xFF3B2878, 0xCC181B38),
    CYBER("CYBER", 0xFF22D3EE, 0xFF34D399, 0xFF155E75, 0xFF0E7490, 0xCC132338),
    EMERALD("EMERALD", 0xFF10B981, 0xFF6EE7B7, 0xFF064E3B, 0xFF047857, 0xCC0B2A22),
    MATRIX("MATRIX", 0xFF4ADE80, 0xFFA3E635, 0xFF14532D, 0xFF166534, 0xCC0F291A),
    CRIMSON("CRIMSON", 0xFFF43F5E, 0xFFFB923C, 0xFF7F1D1D, 0xFF991B1B, 0xCC2C131B),
    AMETHYST("AMETHYST", 0xFFC084FC, 0xFFF472B6, 0xFF4C1D95, 0xFF5B21B6, 0xCC231636),
    GOLD("GOLD", 0xFFFBBF24, 0xFFFDE047, 0xFF78350F, 0xFF92400E, 0xCC2B1F0C),
    ARCTIC("ARCTIC", 0xFF93C5FD, 0xFF67E8F9, 0xFF1E3A5F, 0xFF1D4ED8, 0xCC142238);

    public final String id;
    public final int primary;
    public final int secondary;
    public final int buttonBg;
    public final int buttonHover;
    public final int activeTabBg;

    PulseOptTheme(String id, int primary, int secondary, int buttonBg, int buttonHover, int activeTabBg) {
        this.id = id;
        this.primary = primary;
        this.secondary = secondary;
        this.buttonBg = buttonBg;
        this.buttonHover = buttonHover;
        this.activeTabBg = activeTabBg;
    }

    public static PulseOptTheme byId(String id) {
        if (id != null) {
            for (PulseOptTheme t : values()) {
                if (t.id.equalsIgnoreCase(id)) {
                    return t;
                }
            }
        }
        return ZENITH;
    }

    public PulseOptTheme next() {
        PulseOptTheme[] all = values();
        return all[(this.ordinal() + 1) % all.length];
    }
}
