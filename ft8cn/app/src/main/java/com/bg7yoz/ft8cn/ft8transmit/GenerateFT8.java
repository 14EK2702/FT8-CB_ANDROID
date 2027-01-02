package com.bg7yoz.ft8cn.ft8transmit;

import com.bg7yoz.ft8cn.Ft8Message;
import com.bg7yoz.ft8cn.GeneralVariables;
import com.bg7yoz.ft8cn.R;
import com.bg7yoz.ft8cn.ft8signal.FT8Package;
import com.bg7yoz.ft8cn.ui.ToastMessage;

public class GenerateFT8 {
    private static final String TAG = "GenerateFT8";
    private static final int FTX_LDPC_K = 91;
    public static final int FTX_LDPC_K_BYTES = (FTX_LDPC_K + 7) / 8;
    private static final int FT8_NN = 79;
    private static final float FT8_SYMBOL_PERIOD = 0.160f;
    private static final float FT8_SYMBOL_BT = 2.0f;
    private static final float FT8_SLOT_TIME = 15.0f;

    public static final int num_tones = FT8_NN;
    public static final float symbol_period = FT8_SYMBOL_PERIOD;
    private static final float symbol_bt = FT8_SYMBOL_BT;

    static {
        System.loadLibrary("ft8cn");
    }

    public static int checkI3ByCallsign(String callsign) {
        if (callsign == null || callsign.length() == 0) {
            return 0;
        }
        if (callsign.length() >= 2) {
            String substring = callsign.substring(callsign.length() - 2);
            if (substring.equals("/P")) {
                return (callsign.length() <= 8 && !isCbCallsign(callsign)) ? 2 : 4;
            }
            if (substring.equals("/R")) {
                return (callsign.length() <= 8 && !isCbCallsign(callsign)) ? 1 : 4;
            }
        }
        if (callsign.contains("/") || callsign.length() > 6 || isCbCallsign(callsign)) {
            return 4;
        }
        return 1;
    }

    public static String byteToBinString(byte[] data) {
        if (data == null) {
            return "";
        }
        StringBuilder string = new StringBuilder();
        for (int i = 0; i < data.length; i++) {
            string.append(String.format(",%8s", Integer.toBinaryString(data[i] & 0xff)).replace(" ", "0"));
        }
        return string.toString();
    }

    public static String byteToHexString(byte[] data) {
        StringBuilder string = new StringBuilder();
        for (int i = 0; i < data.length; i++) {
            string.append(String.format(",%02X", data[i]));
        }
        return string.toString();
    }

    public static boolean isCbCallsign(String callsign) {
        if (callsign == null) return false;
        String clean = callsign.replace("<", "").replace(">", "").trim().toUpperCase();
        return clean.matches("^[0-9]{1,3}[A-Z]{1,4}[0-9]{1,4}(/[A-Z0-9]{1,3})?$");
    }



    public static boolean checkIsStandardCallsign(String callsign) {
        if (callsign == null || isCbCallsign(callsign)) {
            return false;
        }
        String temp;
        if (callsign.endsWith("/P") || callsign.endsWith("/R")) {
            temp = callsign.substring(0, callsign.length() - 2);
        } else {
            temp = callsign;
        }
        return temp.matches("[A-Z0-9]?[A-Z0-9][0-9][A-Z][A-Z0-9]?[A-Z]?");
    }

    private static boolean checkIsReport(String extraInfo) {
        if (extraInfo == null) return false;
        if (extraInfo.equals("73") || extraInfo.equals("RRR")
                || extraInfo.equals("RR73") || extraInfo.equals("")) {
            return false;
        }
        return !extraInfo.trim().matches("[A-Z][A-Z][0-9][0-9]");
    }

    public static float[] generateFt8(Ft8Message msg, float frequency, int sample_rate) {
        return generateFt8(msg, frequency, sample_rate, true);
    }

    public static byte[] generateA91(Ft8Message msg, boolean hasModifier) {
        if (msg.callsignFrom == null || msg.callsignFrom.length() < 3) {
            ToastMessage.show(GeneralVariables.getStringFromResource(R.string.callsign_error));
            return null;
        }
        byte[] packed = new byte[FTX_LDPC_K_BYTES];
        msg.callsignTo = msg.callsignTo != null ? msg.callsignTo.replace("<", "").replace(">", "") : "";
        msg.callsignFrom = msg.callsignFrom.replace("<", "").replace(">", "");

        if (msg.callsignFrom.length() > 0) {
            Ft8Message.hashList.addHash(FT8Package.getHash22(msg.callsignFrom), msg.callsignFrom);
            Ft8Message.hashList.addHash(FT8Package.getHash12(msg.callsignFrom), msg.callsignFrom);
            Ft8Message.hashList.addHash(FT8Package.getHash10(msg.callsignFrom), msg.callsignFrom);
        }
        if (msg.callsignTo.length() > 0 && !msg.checkIsCQ()) {
            Ft8Message.hashList.addHash(FT8Package.getHash22(msg.callsignTo), msg.callsignTo);
            Ft8Message.hashList.addHash(FT8Package.getHash12(msg.callsignTo), msg.callsignTo);
            Ft8Message.hashList.addHash(FT8Package.getHash10(msg.callsignTo), msg.callsignTo);
        }

        if (hasModifier) {
            msg.modifier = GeneralVariables.toModifier;
        } else {
            msg.modifier = "";
        }

        if (msg.i3 != 0) {
            boolean hasCb = isCbCallsign(msg.callsignFrom) || isCbCallsign(msg.callsignTo);
            boolean isGrid = msg.extraInfo != null && msg.extraInfo.trim().toUpperCase().matches("^[A-R]{2}[0-9]{2}$");

            if (hasCb && !msg.checkIsCQ() && (checkIsReport(msg.extraInfo) || isGrid)) {
                msg.i3 = 0;
                msg.n3 = 0;
                String info = msg.extraInfo != null ? msg.extraInfo.trim().toUpperCase() : "";
                if (checkIsReport(info)) {
                    try {
                        boolean hasR = info.startsWith("R");
                        int val = Integer.parseInt(hasR ? info.substring(1) : info);
                        info = (hasR ? "R" : "") + (val >= 0 ? String.format("+%02d", val) : String.format("-%02d", Math.abs(val)));
                    } catch (Exception ignored) {
                    }
                }
                String cbFreeText = (msg.callsignTo + " " + info).trim().toUpperCase();
                if (cbFreeText.length() > 13) {
                    cbFreeText = cbFreeText.substring(0, 13);
                }
                msg.extraInfo = cbFreeText;
                packFreeTextTo77(cbFreeText, packed);
                return packed;
            } else if (!checkIsStandardCallsign(msg.callsignFrom)
                    && (!checkIsReport(msg.extraInfo) || msg.checkIsCQ())) {
                msg.i3 = 4;
            } else if (msg.callsignFrom.endsWith("/P")
                    || (msg.callsignTo.endsWith("/P") && (!msg.callsignFrom.endsWith("/P")))) {
                msg.i3 = 2;
            } else {
                msg.i3 = 1;
            }
        }



        if (msg.i3 == 1 || msg.i3 == 2) {
            packed = FT8Package.generatePack77_i1(msg);
        } else if (msg.i3 == 4) {
            packed = FT8Package.generatePack77_i4(msg);
        } else {
            packFreeTextTo77(msg.getMessageText(), packed);
        }

        return packed;
    }

    public static float[] generateFt8(Ft8Message msg, float frequency, int sample_rate, boolean hasModifier) {
        return generateFt8ByA91(generateA91(msg, hasModifier), frequency, sample_rate);
    }

    public static float[] generateFt8ByA91(byte[] a91, float frequency, int sample_rate) {
        if (a91 == null) {
            return null;
        }
        byte[] tones = new byte[num_tones];
        ft8_encode(a91, tones);

        int num_samples = (int) (0.5f + num_tones * symbol_period * sample_rate);
        float[] signal = new float[num_samples];
        for (int i = 0; i < num_samples; i++) {
            signal[i] = 0;
        }

        synth_gfsk(tones, num_tones, frequency, symbol_bt, symbol_period, sample_rate, signal, 0);
        return signal;
    }

    private static native int packFreeTextTo77(String msg, byte[] c77);

    private static native int pack77(String msg, byte[] c77);

    private static native void ft8_encode(byte[] payload, byte[] tones);

    private static native void synth_gfsk(byte[] symbols, int n_sym, float f0,
                                          float symbol_bt, float symbol_period,
                                          int signal_rate, float[] signal, int offset);
}

