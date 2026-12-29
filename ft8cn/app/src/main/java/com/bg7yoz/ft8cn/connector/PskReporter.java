package com.bg7yoz.ft8cn.connector;

import android.util.Log;

import com.bg7yoz.ft8cn.Ft8Message;
import com.bg7yoz.ft8cn.GeneralVariables;
import com.bg7yoz.ft8cn.timer.UtcTimer;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PskReporter {
    private static final String TAG = "PskReporter";
    private static final String PSK_HOST = "report.pskreporter.info";
    private static final int PSK_PORT = 4739;
    private static final String SOFTWARE_NAME = "FT8-CB Android v1.0";
    private static final long DEDUP_INTERVAL_MS = 5 * 60 * 1000L; // 5 minutes par indicatif
    private static final long SEND_INTERVAL_MS = 30 * 1000L; // Envoi groupé toutes les 30s

    private static final int OBSERVATION_DOMAIN_ID = new Random().nextInt();
    private static int sequenceNumber = 0;
    private static long lastSendTime = 0;
    private static int descriptorSentCount = 0;

    private static final List<SpotItem> pendingSpots = new ArrayList<>();
    private static final Map<String, Long> recentSpotsCache = new HashMap<>();
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    private static class SpotItem {
        String callsign;
        long freqHz;
        int snr;
        String mode;
        String grid;
        long utcSec;

        SpotItem(String callsign, long freqHz, int snr, String mode, String grid, long utcSec) {
            this.callsign = callsign;
            this.freqHz = freqHz;
            this.snr = snr;
            this.mode = mode;
            this.grid = grid;
            this.utcSec = utcSec;
        }
    }

    public static synchronized void addDecodedMessages(ArrayList<Ft8Message> messages) {
        if (!GeneralVariables.enablePskReporter) return;
        if (GeneralVariables.myCallsign == null || GeneralVariables.myCallsign.trim().length() < 3) return;
        if (GeneralVariables.getMyMaidenheadGrid() == null || GeneralVariables.getMyMaidenheadGrid().trim().length() < 4) return;
        if (messages == null || messages.isEmpty()) return;

        long now = System.currentTimeMillis();
        long utcSec = UtcTimer.getSystemTime() / 1000L;

        // Nettoyer le cache des doublons > 5 minutes
        recentSpotsCache.entrySet().removeIf(entry -> (now - entry.getValue()) > DEDUP_INTERVAL_MS);

        for (Ft8Message msg : messages) {
            if (msg == null) continue;
            String fromCall = msg.getCallsignFrom();
            if (fromCall == null || fromCall.isEmpty() || fromCall.equals("...") || fromCall.equals("<...>")) {
                continue;
            }
            fromCall = fromCall.replace("<", "").replace(">", "").trim().toUpperCase();

            // Ignorer son propre indicatif ou les mots-clés
            if (fromCall.length() < 3 || fromCall.equals("CQ") || fromCall.equals("DE") || fromCall.equals("QRZ")
                    || GeneralVariables.checkIsMyCallsign(fromCall)) {
                continue;
            }

            String cacheKey = fromCall + "_" + msg.band;
            if (recentSpotsCache.containsKey(cacheKey)) {
                continue;
            }

            long totalFreqHz = msg.band + Math.round(msg.freq_hz);
            String grid = "";
            if (msg.maidenGrid != null && msg.maidenGrid.trim().matches("^[A-R]{2}[0-9]{2}([A-X]{2})?$")) {
                grid = msg.maidenGrid.trim().toUpperCase();
            }

            pendingSpots.add(new SpotItem(fromCall, totalFreqHz, msg.snr, "FT8", grid, utcSec));
            recentSpotsCache.put(cacheKey, now);
        }

        if (!pendingSpots.isEmpty() && (now - lastSendTime) >= SEND_INTERVAL_MS) {
            final List<SpotItem> batch = new ArrayList<>(pendingSpots);
            pendingSpots.clear();
            lastSendTime = now;
            executor.execute(() -> sendIpfixPacket(batch));
        }
    }

    private static void sendIpfixPacket(List<SpotItem> spots) {
        if (spots.isEmpty()) return;
        try {
            String rxCall = GeneralVariables.myCallsign.replace("<", "").replace(">", "").trim().toUpperCase();
            String rxGrid = GeneralVariables.getMyMaidenheadGrid().trim().toUpperCase();

            byte[] rxRecord = buildReceiverRecord(rxCall, rxGrid, SOFTWARE_NAME);
            byte[] txRecords = buildSenderRecords(spots);

            boolean includeDescriptors = (descriptorSentCount < 3);
            if (includeDescriptors) {
                descriptorSentCount++;
            }

            byte[] rxDesc = includeDescriptors ? buildReceiverDescriptor() : new byte[0];
            byte[] txDesc = includeDescriptors ? buildSenderDescriptor() : new byte[0];

            int totalLength = 16 + rxDesc.length + txDesc.length + rxRecord.length + txRecords.length;

            ByteArrayOutputStream baos = new ByteArrayOutputStream(totalLength);
            DataOutputStream dos = new DataOutputStream(baos);

            // IPFIX Header (16 bytes)
            dos.writeShort(0x000A); // Version 10
            dos.writeShort(totalLength);
            dos.writeInt((int) (System.currentTimeMillis() / 1000L));
            dos.writeInt(++sequenceNumber);
            dos.writeInt(OBSERVATION_DOMAIN_ID);

            dos.write(rxDesc);
            dos.write(txDesc);
            dos.write(rxRecord);
            dos.write(txRecords);
            dos.flush();

            byte[] packetData = baos.toByteArray();
            InetAddress address = InetAddress.getByName(PSK_HOST);
            try (DatagramSocket socket = new DatagramSocket()) {
                DatagramPacket packet = new DatagramPacket(packetData, packetData.length, address, PSK_PORT);
                socket.send(packet);
                Log.d(TAG, "PSK Reporter : " + spots.size() + " spot(s) envoyé(s) sur 27 MHz");
            }
        } catch (Exception e) {
            Log.e(TAG, "Erreur envoi PSK Reporter : " + e.getMessage());
        }
    }

    private static byte[] buildReceiverDescriptor() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeShort(0x0003); // Options Template Set ID
        dos.writeShort(28);     // Length
        dos.writeShort(0x9992); // Template ID
        dos.writeShort(3);      // Field Count
        dos.writeShort(0);      // Scope Field Count

        // receiverCallsign (30351)
        dos.writeShort(0x8000 | 1);
        dos.writeShort(0xFFFF);
        dos.writeInt(30351);

        // receiverLocator (30351)
        dos.writeShort(0x8000 | 2);
        dos.writeShort(0xFFFF);
        dos.writeInt(30351);

        // decodingSoftware (30351)
        dos.writeShort(0x8000 | 3);
        dos.writeShort(0xFFFF);
        dos.writeInt(30351);

        dos.flush();
        return baos.toByteArray();
    }

    private static byte[] buildSenderDescriptor() throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        DataOutputStream dos = new DataOutputStream(baos);
        dos.writeShort(0x0002); // Data Template Set ID
        dos.writeShort(52);     // Length
        dos.writeShort(0x9993); // Template ID
        dos.writeShort(6);      // Field Count

        // senderCallsign
        dos.writeShort(0x8000 | 1);
        dos.writeShort(0xFFFF);
        dos.writeInt(30351);

        // frequency (5 bytes)
        dos.writeShort(0x8000 | 5);
        dos.writeShort(5);
        dos.writeInt(30351);

        // sNR (1 byte)
        dos.writeShort(0x8000 | 6);
        dos.writeShort(1);
        dos.writeInt(30351);

        // mode
        dos.writeShort(0x8000 | 10);
        dos.writeShort(0xFFFF);
        dos.writeInt(30351);

        // senderLocator
        dos.writeShort(0x8000 | 11);
        dos.writeShort(0xFFFF);
        dos.writeInt(30351);

        // flowStartSeconds (4 bytes)
        dos.writeShort(150);
        dos.writeShort(4);

        dos.flush();
        return baos.toByteArray();
    }

    private static byte[] buildReceiverRecord(String call, String grid, String software) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        writeVarString(payload, call);
        writeVarString(payload, grid);
        writeVarString(payload, software);

        int rawLen = 4 + payload.size();
        int pad = (4 - (rawLen % 4)) % 4;
        int totalLen = rawLen + pad;

        ByteArrayOutputStream set = new ByteArrayOutputStream(totalLen);
        DataOutputStream dos = new DataOutputStream(set);
        dos.writeShort(0x9992);
        dos.writeShort(totalLen);
        dos.write(payload.toByteArray());
        for (int i = 0; i < pad; i++) dos.writeByte(0);
        dos.flush();
        return set.toByteArray();
    }

    private static byte[] buildSenderRecords(List<SpotItem> spots) throws IOException {
        ByteArrayOutputStream payload = new ByteArrayOutputStream();
        DataOutputStream pDos = new DataOutputStream(payload);

        for (SpotItem s : spots) {
            writeVarString(payload, s.callsign);
            // Frequency 5 bytes big-endian
            pDos.writeByte((int) ((s.freqHz >> 32) & 0xFF));
            pDos.writeInt((int) (s.freqHz & 0xFFFFFFFFL));
            // SNR 1 byte signed
            pDos.writeByte((byte) s.snr);
            writeVarString(payload, s.mode);
            writeVarString(payload, s.grid);
            // flowStartSeconds 4 bytes
            pDos.writeInt((int) s.utcSec);
        }
        pDos.flush();

        int rawLen = 4 + payload.size();
        int pad = (4 - (rawLen % 4)) % 4;
        int totalLen = rawLen + pad;
        ByteArrayOutputStream set = new ByteArrayOutputStream(totalLen);
        DataOutputStream dos = new DataOutputStream(set);
        dos.writeShort(0x9993);
        dos.writeShort(totalLen);
        dos.write(payload.toByteArray());
        for (int i = 0; i < pad; i++) dos.writeByte(0);
        dos.flush();
        return set.toByteArray();
    }
    private static void writeVarString(ByteArrayOutputStream out, String str) throws IOException {
        byte[] bytes = (str != null ? str : "").getBytes(StandardCharsets.UTF_8);
        int len = Math.min(bytes.length, 254);
        out.write(len);
        out.write(bytes, 0, len);
    }
}