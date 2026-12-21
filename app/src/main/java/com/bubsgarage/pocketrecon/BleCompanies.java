package com.bubsgarage.pocketrecon;

/**
 * A few Bluetooth SIG company IDs (from BLE manufacturer data) for v0.1.
 * The full signature library replaces this in a later build.
 */
final class BleCompanies {
    private BleCompanies() {}

    static String name(int id) {
        switch (id) {
            case 0x0006: return "Microsoft";
            case 0x000F: return "Broadcom";
            case 0x001D: return "Qualcomm";
            case 0x004C: return "Apple";
            case 0x0059: return "Nordic Semi";
            case 0x0075: return "Samsung";
            case 0x0087: return "Garmin";
            case 0x00E0: return "Google";
            default: return null;
        }
    }
}
