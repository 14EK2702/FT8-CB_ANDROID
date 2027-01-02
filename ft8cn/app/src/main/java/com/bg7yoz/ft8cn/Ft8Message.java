package com.bg7yoz.ft8cn;

import android.annotation.SuppressLint;
import android.util.Log;

import androidx.annotation.NonNull;

import com.bg7yoz.ft8cn.database.DatabaseOpr;
import com.bg7yoz.ft8cn.ft8signal.FT8Package;
import com.bg7yoz.ft8cn.ft8transmit.GenerateFT8;
import com.bg7yoz.ft8cn.ft8transmit.TransmitCallsign;
import com.bg7yoz.ft8cn.maidenhead.MaidenheadGrid;
import com.bg7yoz.ft8cn.rigs.BaseRigOperation;
import com.bg7yoz.ft8cn.timer.UtcTimer;
import com.google.android.gms.maps.model.LatLng;

import java.text.SimpleDateFormat;
import java.util.ArrayList;

public class Ft8Message {
    private static String TAG = "Ft8Message";
    public int i3 = 0;
    public int n3 = 0;
    public int signalFormat = FT8Common.FT8_MODE;
    public long utcTime;
    public boolean isValid;
    public int snr = 0;
    public float time_sec = 0;
    public float freq_hz = 0;
    public int score = 0;
    public int messageHash;

    public String callsignFrom = null;
    public String callsignTo = null;
    public String modifier = null;
    public String extraInfo = null;
    public String maidenGrid = null;

    public String rtty_state = null;
    public int r_flag = 0;
    public int rtty_tu;
    public int eu_serial;
    public String arrl_rac;
    public String arrl_class;
    public String dx_call_to2;

    public int report = -100;
    public long callFromHash10 = 0;
    public long callFromHash12 = 0;
    public long callFromHash22 = 0;
    public long callToHash10 = 0;
    public long callToHash12 = 0;
    public long callToHash22 = 0;
    public long band;

    public String fromWhere = null;
    public String toWhere = null;

    public boolean isQSL_Callsign = false;

    public static MessageHashMap hashList = new MessageHashMap();

    public boolean fromDxcc = false;
    public boolean fromItu = false;
    public boolean fromCq = false;
    public boolean toDxcc = false;
    public boolean toItu = false;
    public boolean toCq = false;

    public LatLng fromLatLng = null;
    public LatLng toLatLng = null;

    public boolean isWeakSignal = false;

    @NonNull
    @SuppressLint({"SimpleDateFormat", "DefaultLocale"})
    @Override
    public String toString() {
        return String.format("%s %d %+4.2f %4.0f  ~  %s Hash : %#06X",
                new SimpleDateFormat("HHmmss").format(utcTime),
                snr, time_sec, freq_hz, getMessageText(), messageHash);
    }

    public Ft8Message(int signalFormat) {
        this.signalFormat = signalFormat;
    }

    public Ft8Message(String callTo, String callFrom, String extraInfo) {
        this.callsignTo = callTo.toUpperCase();
        this.callsignFrom = callFrom.toUpperCase();
        this.extraInfo = extraInfo.toUpperCase();
    }

    public Ft8Message(int i3, int n3, String callTo, String callFrom, String extraInfo) {
        this.callsignTo = callTo;
        this.callsignFrom = callFrom;
        this.extraInfo = extraInfo;
        this.i3 = i3;
        this.n3 = n3;
        this.utcTime = UtcTimer.getSystemTime();
    }

    public Ft8Message(Ft8Message message) {
        if (message != null) {
            signalFormat = message.signalFormat;
            utcTime = message.utcTime;
            isValid = message.isValid;
            snr = message.snr;
            time_sec = message.time_sec;
            freq_hz = message.freq_hz;
            score = message.score;
            band = message.band;
            messageHash = message.messageHash;

            if (message.callsignFrom != null && message.callsignFrom.equals("<...>")) {
                callsignFrom = hashList.getCallsign(new long[]{message.callFromHash10, message.callFromHash12, message.callFromHash22});
            } else {
                callsignFrom = message.callsignFrom;
            }

            if (message.callsignTo != null && message.callsignTo.equals("<...>")) {
                callsignTo = hashList.getCallsign(new long[]{message.callToHash10, message.callToHash12, message.callToHash22});
            } else {
                callsignTo = message.callsignTo;
            }
            if (message.i3 == 4 && message.callsignFrom != null) {
                hashList.addHash(FT8Package.getHash22(message.callsignFrom), message.callsignFrom);
                hashList.addHash(FT8Package.getHash12(message.callsignFrom), message.callsignFrom);
                hashList.addHash(FT8Package.getHash10(message.callsignFrom), message.callsignFrom);
            }

            extraInfo = message.extraInfo;
            maidenGrid = message.maidenGrid;
            report = message.report;
            callToHash10 = message.callToHash10;
            callToHash12 = message.callToHash12;
            callToHash22 = message.callToHash22;
            callFromHash10 = message.callFromHash10;
            callFromHash12 = message.callFromHash12;
            callFromHash22 = message.callFromHash22;

            i3 = message.i3;
            n3 = message.n3;

            // Support des rapports et fins de QSO CB en texte libre (ex: "14RC123 -05", "14RC123 R-05", "14RC123 RR73", "14RC123 73")
            if (i3 == 0 && n3 == 0 && extraInfo != null) {
                String cleanText = extraInfo.trim().toUpperCase();
                String[] parts = cleanText.split("\\s+");
                if (parts.length == 2 && (parts[1].matches("^R?[+-][0-9]{1,2}$")
                        || parts[1].matches("^[A-R]{2}[0-9]{2}$")
                        || parts[1].equals("RR73") || parts[1].equals("RRR") || parts[1].equals("73")))
                {
                    callsignTo = parts[0];
                    extraInfo = parts[1];
                    if (GeneralVariables.checkIsMyCallsign(callsignTo)) {
                        for (int k = GeneralVariables.transmitMessages.size() - 1; k >= 0; k--) {
                            Ft8Message prev = GeneralVariables.transmitMessages.get(k);
                            if (prev.band == band && Math.abs(prev.freq_hz - freq_hz) < 30.0f
                                    && prev.callsignFrom != null && prev.callsignFrom.length() >= 3
                                    && !prev.callsignFrom.equals("<...>")
                                    && !GeneralVariables.checkIsMyCallsign(prev.callsignFrom)) {
                                callsignFrom = prev.callsignFrom;
                                break;
                            }
                        }
                    }
                }
                // Support des CQ CB en texte libre (ex: "CQ 14EK2702" ou "CQ DX 14EK2702")
                if (parts.length >= 2 && (parts[0].equals("CQ") || parts[0].equals("DE") || parts[0].equals("QRZ"))) {
                    callsignTo = parts[0];
                    if (parts.length == 2) {
                        callsignFrom = parts[1];
                    } else {
                        modifier = parts[1];
                        callsignFrom = parts[2];
                    }
                }
            }


            hashList.addHash(callToHash10, callsignTo);
            hashList.addHash(callToHash12, callsignTo);
            hashList.addHash(callToHash22, callsignTo);
            hashList.addHash(callFromHash10, callsignFrom);
            hashList.addHash(callFromHash12, callsignFrom);
            hashList.addHash(callFromHash22, callsignFrom);

            rtty_tu = message.rtty_tu;
            rtty_state = message.rtty_state;
            r_flag = message.r_flag;
            eu_serial = message.eu_serial;
            arrl_class = message.arrl_class;
            arrl_rac = message.arrl_rac;
            dx_call_to2 = message.dx_call_to2;
        }
    }

    @SuppressLint("DefaultLocale")
    public String getFreq_hz() {
        return String.format("%04.0f", freq_hz);
    }

    public String getMessageText(boolean showWeekSignal) {
        if (isWeakSignal && showWeekSignal) {
            return "*" + getMessageText();
        } else {
            return getMessageText();
        }
    }

    @SuppressLint("DefaultLocale")
    public String getMessageText() {
        if (i3 == 0 && n3 == 0) {
            if (extraInfo == null) return "";
            if (extraInfo.length() < 13) {
                return String.format("%-13s", extraInfo.toUpperCase());
            } else {
                return extraInfo.toUpperCase().substring(0, 13);
            }
        }
        if (i3 == 0 && (n3 == 3 || n3 == 4)) {
            return String.format("%s %s %s%d%s %s",
                    callsignTo, callsignFrom, r_flag == 0 ? "" : "R ",
                    eu_serial, arrl_class, arrl_rac);
        }
        if (i3 == 0 && (n3 == 1)) {
            return String.format("%s RR73; %s %s %s%d",
                    callsignTo, dx_call_to2,
                    hashList.getCallsign(new long[]{callFromHash10}),
                    report > 0 ? "+" : "-", report);
        }
        if (i3 == 3) {
            return String.format("%s%s %s %s%d %s",
                    rtty_tu == 0 ? "" : "TU; ", callsignTo, callsignFrom,
                    r_flag == 0 ? "" : "R ", report, rtty_state);
        }
        if (i3 == 5) {
            return String.format("%s %s %s%d%04d %s",
                    callsignTo, callsignFrom, r_flag == 0 ? "" : "R ",
                    report, eu_serial, maidenGrid).trim();
        }
        if (modifier != null && checkIsCQ()) {
            if (modifier.matches("[0-9]{3}|[A-Z]{1,4}")) {
                return String.format("%s %s %s %s", callsignTo, modifier, callsignFrom, extraInfo != null ? extraInfo : "").trim();
            }
        }
        return String.format("%s %s %s", callsignTo, callsignFrom, extraInfo != null ? extraInfo : "").trim();
    }

    @SuppressLint("DefaultLocale")
    public String getDt() {
        return String.format("%.1f", time_sec);
    }

    @SuppressLint("DefaultLocale")
    public String getdB() {
        return String.valueOf(snr);
    }

    public boolean isEvenSequence() {
        if (signalFormat == FT8Common.FT8_MODE) {
            return (utcTime / 1000) % 15 == 0;
        } else {
            return (utcTime / 100) % 75 == 0;
        }
    }

    @SuppressLint("DefaultLocale")

    public int getSequence() {
        if (signalFormat == FT8Common.FT8_MODE) {
            return (int) ((((utcTime + 750) / 1000) / 15) % 2);
        } else {
            return (int) (((utcTime + 370) / 100) / 75) % 2;
        }
    }
    @SuppressLint("DefaultLocale")
    public int getSequence4() {
        if (signalFormat == FT8Common.FT8_MODE) {
            return (int) ((((utcTime + 750) / 1000) / 15) % 4);
        } else {
            return (int) (((utcTime + 370) / 100) / 75) % 4;
        }
    }
    public boolean inMyCall() {
        return GeneralVariables.checkIsMyCallsign(this.callsignFrom)
                || GeneralVariables.checkIsMyCallsign(this.callsignTo);
    }
    public String getCallsignFrom() {
        if (callsignFrom == null) {
            return "";
        }
        return callsignFrom.replace("<", "").replace(">", "");
    }
    public String getCallsignTo() {
        if (callsignTo == null) {
            return "";
        }
        if (callsignTo.length() < 2) {
            return "";
        }
        if (callsignTo.substring(0, 2).equals("CQ") || callsignTo.substring(0, 2).equals("DE")
                || (callsignTo.length() >= 3 && callsignTo.substring(0, 3).equals("QRZ"))) {
            return "";
        }
        return callsignTo.replace("<", "").replace(">", "");
    }
    public String getMaidenheadGrid(DatabaseOpr db) {
        if (i3 != 1 && i3 != 2) {
            return GeneralVariables.getGridByCallsign(callsignFrom, db);
        } else {
            String[] msg = getMessageText().split(" ");
            if (msg.length < 1) {
                return GeneralVariables.getGridByCallsign(callsignFrom, db);
            }
            String s = msg[msg.length - 1];
            if (MaidenheadGrid.checkMaidenhead(s)) {
                return s;
            } else {
                return GeneralVariables.getGridByCallsign(callsignFrom, db);
            }
        }
    }
    public String getToMaidenheadGrid(DatabaseOpr db) {
        if (checkIsCQ()) return "";
        return GeneralVariables.getGridByCallsign(callsignTo, db);
    }
    public boolean checkIsCQ() {
        if (callsignTo != null && !callsignTo.trim().isEmpty()) {
            String s = callsignTo.trim().split("\\s+")[0];
            if (s.equals("CQ") || s.equals("DE") || s.equals("QRZ")) {
                return true;
            }
        }
        if (i3 == 0 && n3 == 0 && extraInfo != null && !extraInfo.trim().isEmpty()) {
            String s = extraInfo.trim().toUpperCase().split("\\s+")[0];
            return (s.equals("CQ") || s.equals("DE") || s.equals("QRZ"));
        }
        return false;
    }

    public String getCommandInfo() {
        return getCommandInfoByI3N3(i3, n3);
    }

    @SuppressLint("DefaultLocale")
    public static String getCommandInfoByI3N3(int i, int n) {
        String format = "%d.%d:%s";
        switch (i) {
            case 1:
            case 2:
                return String.format(format, i, 0, GeneralVariables.getStringFromResource(R.string.std_msg));
            case 5:
                return String.format(format, i, 0, "EU VHF");
            case 3:
                return String.format(format, i, 0, GeneralVariables.getStringFromResource(R.string.rtty_ru_msg));
            case 4:
                return String.format(format, i, 0, GeneralVariables.getStringFromResource(R.string.none_std_msg));
            case 0:
                switch (n) {
                    case 0:
                        return String.format(format, i, n, GeneralVariables.getStringFromResource(R.string.free_text));
                    case 1:
                        return String.format(format, i, n, GeneralVariables.getStringFromResource(R.string.dXpedition));
                    case 3:
                    case 4:
                        return String.format(format, i, n, GeneralVariables.getStringFromResource(R.string.field_day));
                    case 5:
                        return String.format(format, i, n, GeneralVariables.getStringFromResource(R.string.telemetry));
                }
        }
        return "";
    }

    public TransmitCallsign getFromCallTransmitCallsign() {
        return new TransmitCallsign(this.i3, this.n3, this.callsignFrom, freq_hz,
                this.getSequence(), snr);
    }

    public TransmitCallsign getToCallTransmitCallsign() {
        if (report == -100) {
            return new TransmitCallsign(this.i3, this.n3, this.callsignTo, freq_hz, (this.getSequence() + 1) % 2, snr);
        } else {
            return new TransmitCallsign(this.i3, this.n3, this.callsignTo, freq_hz, (this.getSequence() + 1) % 2, report);
        }
    }

    @SuppressLint("DefaultLocale")
    public String toHtml() {
        StringBuilder result = new StringBuilder();
        result.append("<td class=\"default\" >").append(UtcTimer.getDatetimeStr(utcTime)).append("</td>\n");
        result.append("<td class=\"default\" >").append(getdB()).append("</td>\n");
        result.append("<td class=\"default\" >").append(String.format("%.1f", time_sec)).append("</td>\n");
        result.append("<td class=\"default\" >").append(String.format("%.0f", freq_hz)).append("</td>\n");
        result.append("<td class=\"default\" >").append(getMessageText()).append("</td>\n");
        result.append("<td class=\"default\" >").append(BaseRigOperation.getFrequencyStr(band)).append("</td>\n");
        return result.toString();
    }
}
