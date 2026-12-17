package com.iqoo.iostheme;

public final class SimLabelsCheck {
    private static void expect(SimLabels actual, String first, String second) {
        if (!first.equals(actual.first()) || !second.equals(actual.second())) throw new AssertionError(actual);
    }

    public static void main(String[] args) {
        expect(SimLabels.of(true, "", "   "), "", "");
        expect(SimLabels.of(true, " 工作 ", null), "工作", "");
        expect(SimLabels.of(true, "", "生活"), "", "生活");
        expect(SimLabels.of(true, "数据", "主号"), "数据", "主号");
        expect(SimLabels.of(false, "数据", "主号"), "", "");
        expect(SimLabels.of(true, "四个汉字", "超过四个字"), "四个汉字", "");
        expect(SimLabels.of(true, "超过四个字", "主号"), "", "主号");
        // Measured dual-SIM header at 3.5 px/dp, including the adjacent Wi-Fi slot.
        for (int wifi : new int[]{0,53,63}) {
            int limit = SimLabels.carrierLimit(497,wifi,3.5f);
            for (int badge : new int[]{54, 88, 121, 154}) {
                int width = SimLabels.carrierWidth(limit,52+14,badge,7,165);
                if (width != 165 || 52+14+badge+7+7+width+11+wifi > 497)
                    throw new AssertionError("carrier space for badge " + badge + ": " + width);
            }
        }
        if (SimLabels.carrierWidth(343,59,88,11,165) != 165) throw new AssertionError("short label");
        System.out.println("SIM label combinations and carrier widths OK");
    }
}
