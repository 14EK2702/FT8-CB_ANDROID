package com.bg7yoz.ft8cn.ft8transmit;

import android.annotation.SuppressLint;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.util.Log;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

import com.bg7yoz.ft8cn.FT8Common;
import com.bg7yoz.ft8cn.Ft8Message;
import com.bg7yoz.ft8cn.GeneralVariables;
import com.bg7yoz.ft8cn.R;
import com.bg7yoz.ft8cn.connector.ConnectMode;
import com.bg7yoz.ft8cn.database.ControlMode;
import com.bg7yoz.ft8cn.database.DatabaseOpr;
import com.bg7yoz.ft8cn.log.QSLRecord;
import com.bg7yoz.ft8cn.rigs.BaseRigOperation;
import com.bg7yoz.ft8cn.timer.OnUtcTimer;
import com.bg7yoz.ft8cn.timer.UtcTimer;
import com.bg7yoz.ft8cn.ui.ToastMessage;

import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class FT8TransmitSignal {
    private static final String TAG = "FT8TransmitSignal";

    private boolean transmitFreeText = false;
    private String freeText = "FREE TEXT";

    private final DatabaseOpr databaseOpr;
    private TransmitCallsign toCallsign;
    public MutableLiveData<TransmitCallsign> mutableToCallsign = new MutableLiveData<>();

    private int functionOrder = 6;
    public MutableLiveData<Integer> mutableFunctionOrder = new MutableLiveData<>();
    private boolean activated = false;
    public MutableLiveData<Boolean> mutableIsActivated = new MutableLiveData<>();
    public int sequential;
    public MutableLiveData<Integer> mutableSequential = new MutableLiveData<>();
    private boolean isTransmitting = false;
    public MutableLiveData<Boolean> mutableIsTransmitting = new MutableLiveData<>();
    public MutableLiveData<String> mutableTransmittingMessage = new MutableLiveData<>();

    private long messageStartTime = 0;
    private long messageEndTime = 0;
    private String toMaidenheadGrid = "";
    private int sendReport = 0;
    private int sentTargetReport = -100;

    private int receivedReport = 0;
    private int receiveTargetReport = -100;

    private final OnTransmitSuccess onTransmitSuccess;

    private AudioAttributes attributes = null;
    private AudioFormat myFormat = null;
    private AudioTrack audioTrack = null;

    public UtcTimer utcTimer;

    public ArrayList<FunctionOfTransmit> functionList = new ArrayList<>();
    public MutableLiveData<ArrayList<FunctionOfTransmit>> mutableFunctions = new MutableLiveData<>();

    private final OnDoTransmitted onDoTransmitted;
    private final ExecutorService doTransmitThreadPool = Executors.newCachedThreadPool();
    private final DoTransmitRunnable doTransmitRunnable = new DoTransmitRunnable(this);

    static {
        System.loadLibrary("ft8cn");
    }

    public FT8TransmitSignal(DatabaseOpr databaseOpr,
                             OnDoTransmitted doTransmitted,
                             OnTransmitSuccess onTransmitSuccess) {
        this.onDoTransmitted = doTransmitted;
        this.onTransmitSuccess = onTransmitSuccess;
        this.databaseOpr = databaseOpr;

        setTransmitting(false);
        setActivated(false);

        GeneralVariables.mutableVolumePercent.observeForever(new Observer<Float>() {
            @Override
            public void onChanged(Float aFloat) {
                if (audioTrack != null) {
                    audioTrack.setVolume(aFloat);
                }
            }
        });

        utcTimer = new UtcTimer(FT8Common.FT8_SLOT_TIME_M, false, new OnUtcTimer() {
            @Override
            public void doHeartBeatTimer(long utc) {
            }

            @Override
            public void doOnSecTimer(long utc) {
                if (GeneralVariables.isLaunchSupervisionTimeout()) {
                    setActivated(false);
                    return;
                }
                if (UtcTimer.getNowSequential() == sequential && activated) {
                    if (GeneralVariables.myCallsign.length() < 3) {
                        ToastMessage.show(GeneralVariables.getStringFromResource(R.string.callsign_error));
                        return;
                    }
                    doTransmit();
                }
            }
        });

        utcTimer.start();
    }

    public void transmitNow() {
        if (GeneralVariables.myCallsign.length() < 3) {
            ToastMessage.show(GeneralVariables.getStringFromResource(R.string.callsign_error));
            return;
        }
        if (toCallsign != null) {
            ToastMessage.show(String.format(GeneralVariables.getStringFromResource(R.string.adjust_call_target),
                    toCallsign.callsign));
        }

        resetTargetReport();

        if (UtcTimer.getNowSequential() == sequential) {
            if ((UtcTimer.getSystemTime() % 15000) < 2500) {
                setTransmitting(false);
                doTransmit();
            }
        }
    }

    public void doTransmit() {
        if (!activated) {
            return;
        }
        if (BaseRigOperation.checkIsWSPR2(
                GeneralVariables.band + Math.round(GeneralVariables.getBaseFrequency()))) {
            ToastMessage.show(String.format(GeneralVariables.getStringFromResource(R.string.use_wspr2_error),
                    BaseRigOperation.getFrequencyAllInfo(GeneralVariables.band)));
            setActivated(false);
            return;
        }
        Log.d(TAG, "doTransmit: 开始发射...");
        doTransmitThreadPool.execute(doTransmitRunnable);

        mutableFunctions.postValue(functionList);
    }

    @SuppressLint("DefaultLocale")
    public void setTransmit(TransmitCallsign transmitCallsign,
                            int functionOrder,
                            String toMaidenheadGrid) {
        messageStartTime = 0;

        Log.d(TAG, "准备发射数据...");
        if (toMaidenheadGrid != null && GeneralVariables.checkFun1(toMaidenheadGrid)) {
            this.toMaidenheadGrid = toMaidenheadGrid;
        } else {
            this.toMaidenheadGrid = "";
        }
        mutableToCallsign.postValue(transmitCallsign);
        toCallsign = transmitCallsign;

        if (functionOrder == -1) {
            this.functionOrder = GeneralVariables.checkFunOrderByExtraInfo(toMaidenheadGrid) + 1;
            if (this.functionOrder == 6) {
                this.functionOrder = 1;
            }
        } else {
            this.functionOrder = functionOrder;
        }

        if (transmitCallsign.frequency == 0) {
            transmitCallsign.frequency = GeneralVariables.getBaseFrequency();
        }
        if (GeneralVariables.synFrequency) {
            setBaseFrequency(transmitCallsign.frequency);
        }
        sequential = (toCallsign.sequential + 1) % 2;
        mutableSequential.postValue(sequential);
        generateFun();
        mutableFunctionOrder.postValue(functionOrder);
    }

    @SuppressLint("DefaultLocale")
    public void setBaseFrequency(float freq) {
        GeneralVariables.setBaseFrequency(freq);
        databaseOpr.writeConfig("freq", String.format("%.0f", freq), null);
    }


    public Ft8Message getFunctionCommand(int order) {
            int i3 = GenerateFT8.checkI3ByCallsign(GeneralVariables.myCallsign);
            if (toCallsign != null && toCallsign.callsign != null
                    && GenerateFT8.isCbCallsign(toCallsign.callsign)) {
                i3 = GenerateFT8.checkI3ByCallsign(toCallsign.callsign);
            }
            String target = toCallsign != null ? toCallsign.callsign.replace("<", "").replace(">", "").trim() : "CQ";
            String snrStr = toCallsign != null ? toCallsign.getSnr() : "+00";
            boolean hasCb = GenerateFT8.isCbCallsign(GeneralVariables.myCallsign)
                    || GenerateFT8.isCbCallsign(target);

            switch (order) {
                case 1:
                    resetTargetReport();
                    if (hasCb && !target.equals("CQ")) {
                        String txt = (target + " " + GeneralVariables.getMyMaidenhead4Grid()).trim();
                        return new Ft8Message(0, 0, target, GeneralVariables.myCallsign,
                                txt.length() > 13 ? txt.substring(0, 13) : txt);
                    }
                    return new Ft8Message(i3, 0, target, GeneralVariables.myCallsign,
                            GeneralVariables.getMyMaidenhead4Grid());
                case 2:
                    if (toCallsign != null) sentTargetReport = toCallsign.snr;
                    if (hasCb) {
                        String txt = (target + " " + snrStr).trim();
                        return new Ft8Message(0, 0, target, GeneralVariables.myCallsign,
                                txt.length() > 13 ? txt.substring(0, 13) : txt);
                    }
                    return new Ft8Message(i3, 0, target,
                            GeneralVariables.myCallsign, snrStr);
                case 3:
                    if (toCallsign != null) sentTargetReport = toCallsign.snr;
                    if (hasCb) {
                        String txt = (target + " R" + snrStr).trim();
                        return new Ft8Message(0, 0, target, GeneralVariables.myCallsign,
                                txt.length() > 13 ? txt.substring(0, 13) : txt);
                    }
                    return new Ft8Message(i3, 0, target,
                            GeneralVariables.myCallsign, "R" + snrStr);
                case 4:
                    return new Ft8Message(i3, 0, target,
                            GeneralVariables.myCallsign, "RR73");
                case 5:
                    return new Ft8Message(i3, 0, target,
                            GeneralVariables.myCallsign, "73");
                case 6:
                    resetTargetReport();
                    Ft8Message msg = new Ft8Message(
                            GenerateFT8.checkI3ByCallsign(GeneralVariables.myCallsign), 0, "CQ", GeneralVariables.myCallsign,
                            GeneralVariables.getMyMaidenhead4Grid());
                    msg.modifier = GeneralVariables.toModifier;
                    return msg;
            }

            return new Ft8Message("CQ", GeneralVariables.myCallsign,
                    GeneralVariables.getMyMaidenhead4Grid());
        }


        public void generateFun() {
        GeneralVariables.noReplyCount = 0;
        functionList.clear();
        for (int i = 1; i <= 6; i++) {
            if (functionOrder == 6) {
                functionList.add(new FunctionOfTransmit(6, getFunctionCommand(6), false));
                break;
            } else {
                functionList.add(new FunctionOfTransmit(i, getFunctionCommand(i), false));
            }
        }
        mutableFunctions.postValue(functionList);
        setCurrentFunctionOrder(functionOrder);
    }

    private short[] float2Short(float[] buffer) {
        short[] temp = new short[buffer.length + 8];
        for (int i = 0; i < buffer.length; i++) {
            float x = buffer[i];
            if (x > 1.0)
                x = 1.0f;
            else if (x < -1.0)
                x = -1.0f;
            temp[i] = (short) (x * 32767.0);
        }
        return temp;
    }
    private void playFT8Signal(Ft8Message msg) {
        if (GeneralVariables.connectMode == ConnectMode.NETWORK) {
            Log.d(TAG, "playFT8Signal: 进入网络发射程序，等待音频发送。");
            if (onDoTransmitted != null) {
                onDoTransmitted.onTransmitByWifi(msg);
            }
            long now = System.currentTimeMillis();
            while (isTransmitting) {
                try {
                    Thread.sleep(1);
                    long current = System.currentTimeMillis() - now;
                    if (current > 13100) {
                        isTransmitting = false;
                        break;
                    }
                } catch (InterruptedException e) {
                    e.printStackTrace();
                }
            }
            Log.d(TAG, "playFT8Signal: 退出网络音频发送。");
            afterPlayAudio();
            return;
        }
        if (GeneralVariables.controlMode == ControlMode.CAT) {
            Log.d(TAG, "playFT8Signal: try to transmit over CAT");
            if (onDoTransmitted != null) {
                if (onDoTransmitted.supportTransmitOverCAT()) {
                    onDoTransmitted.onTransmitOverCAT(msg);
                    long now = System.currentTimeMillis();
                    while (isTransmitting) {
                        try {
                            Thread.sleep(1);
                            long current = System.currentTimeMillis() - now;
                            if (current > 13000) {
                                isTransmitting = false;
                                break;
                            }
                        } catch (InterruptedException e) {
                            e.printStackTrace();
                        }
                    }
                    Log.d(TAG, "playFT8Signal: transmitting over CAT is finished.");
                    afterPlayAudio();
                    return;
                }
            }
        }
        float[] buffer = GenerateFT8.generateFt8(msg, GeneralVariables.getBaseFrequency(),
                GeneralVariables.audioSampleRate);
        if (buffer == null) {
            afterPlayAudio();
            return;
        }
        Log.d(TAG, String.format("playFT8Signal: 准备声卡播放....位数：%s,采样率：%d",
                GeneralVariables.audioOutput32Bit ? "Float32" : "Int16",
                GeneralVariables.audioSampleRate));
        attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build();
        myFormat = new AudioFormat.Builder().setSampleRate(GeneralVariables.audioSampleRate)
                .setEncoding(GeneralVariables.audioOutput32Bit ?
                        AudioFormat.ENCODING_PCM_FLOAT : AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build();
        int mySession = 0;
        audioTrack = new AudioTrack(attributes, myFormat,
                GeneralVariables.audioOutput32Bit ? GeneralVariables.audioSampleRate * 15 * 4
                        : GeneralVariables.audioSampleRate * 15 * 2,
                AudioTrack.MODE_STATIC,
                mySession);
        int writeResult;
        if (GeneralVariables.audioOutput32Bit) {
            writeResult = audioTrack.write(buffer, 0, buffer.length,
                    AudioTrack.WRITE_NON_BLOCKING);
        } else {
            short[] audio_data = float2Short(buffer);
            writeResult = audioTrack.write(audio_data, 0, audio_data.length,
                    AudioTrack.WRITE_NON_BLOCKING);
        }
        if (buffer.length > writeResult) {
            Log.e(TAG, String.format("播放缓冲区不足：%d--->%d", buffer.length, writeResult));
        }
        if (writeResult == AudioTrack.ERROR_INVALID_OPERATION
                || writeResult == AudioTrack.ERROR_BAD_VALUE
                || writeResult == AudioTrack.ERROR_DEAD_OBJECT
                || writeResult == AudioTrack.ERROR) {
            Log.e(TAG, String.format("播放出错：%d", writeResult));
            afterPlayAudio();
            return;
        }
        audioTrack.setNotificationMarkerPosition(buffer.length);
        audioTrack.setPlaybackPositionUpdateListener(new AudioTrack.OnPlaybackPositionUpdateListener() {
            @Override
            public void onMarkerReached(AudioTrack audioTrack) {
                afterPlayAudio();
            }
            @Override
            public void onPeriodicNotification(AudioTrack audioTrack) {
            }
        });
        if (audioTrack != null) {
            audioTrack.play();
            audioTrack.setVolume(GeneralVariables.volumePercent);
        }
    }
    private void afterPlayAudio() {
        int finishedOrder = functionOrder;
        if (onDoTransmitted != null) {
            onDoTransmitted.onAfterTransmit(getFunctionCommand(finishedOrder), finishedOrder);
        }
        isTransmitting = false;
        mutableIsTransmitting.postValue(false);
        if (audioTrack != null) {
            audioTrack.release();
            audioTrack = null;
        }
        if (finishedOrder == 5
                && GenerateFT8.isCbCallsign(GeneralVariables.myCallsign)) {
            resetToCQ();
            if (!GeneralVariables.autoCallFollow) {
                setActivated(false);
            }
            setCurrentFunctionOrder(functionOrder);
            mutableFunctionOrder.postValue(functionOrder);
        }
    }

    private void doComplete() {
        messageEndTime = UtcTimer.getSystemTime();
        if (toCallsign == null) return;
        toMaidenheadGrid = GeneralVariables.getGridByCallsign(toCallsign.callsign, databaseOpr);
        if (messageStartTime == 0) {
            messageStartTime = UtcTimer.getSystemTime();
        }
        for (int i = GeneralVariables.transmitMessages.size() - 1; i >= 0; i--) {
            Ft8Message message = GeneralVariables.transmitMessages.get(i);
            if ((GeneralVariables.checkFun3(message.extraInfo)
                    || GeneralVariables.checkFun2(message.extraInfo))
                    && (message.getCallsignFrom().equals(toCallsign.callsign.replace("<", "").replace(">", ""))
                    && GeneralVariables.checkIsMyCallsign(message.callsignTo))) {
                receiveTargetReport = getReportFromExtraInfo(message.extraInfo);
                break;
            }
        }
        for (int i = GeneralVariables.transmitMessages.size() - 1; i >= 0; i--) {
            Ft8Message message = GeneralVariables.transmitMessages.get(i);
            if ((GeneralVariables.checkFun3(message.extraInfo)
                    || GeneralVariables.checkFun2(message.extraInfo))
                    && (message.getCallsignTo().equals(toCallsign.callsign.replace("<", "").replace(">", ""))
                    && GeneralVariables.checkIsMyCallsign(message.callsignFrom))) {
                sentTargetReport = getReportFromExtraInfo(message.extraInfo);
                break;
            }
        }
        messageEndTime = UtcTimer.getSystemTime();
        if (onTransmitSuccess != null) {
            onTransmitSuccess.doAfterTransmit(new QSLRecord(
                    messageStartTime,
                    messageEndTime,
                    GeneralVariables.myCallsign,
                    GeneralVariables.getMyMaidenhead4Grid(),
                    toCallsign.callsign,
                    toMaidenheadGrid,
                    sentTargetReport != -100 ? sentTargetReport : sendReport,
                    receiveTargetReport != -100 ? receiveTargetReport : receivedReport,
                    "FT8",
                    GeneralVariables.band,
                    Math.round(GeneralVariables.getBaseFrequency())
            ));
            GeneralVariables.addQSLCallsign(toCallsign.callsign);
            ToastMessage.show(String.format("QSO : %s , at %s", toCallsign.callsign,
                    BaseRigOperation.getFrequencyAllInfo(GeneralVariables.band)));
        }
    }
    public void setCurrentFunctionOrder(int order) {
        functionOrder = order;
        for (int i = 0; i < functionList.size(); i++) {
            functionList.get(i).setCurrentOrder(order);
        }
        if (order == 1) {
            resetTargetReport();
        }
        if (order == 4 || order == 5) {
            updateQSlRecordList(order, toCallsign);
        }
        mutableFunctions.postValue(functionList);
    }
    private boolean checkCallsignIsCallTo(String fromCall, String toCall) {
        if (fromCall == null || toCall == null) return false;
        String cleanFrom = fromCall.replace("<", "").replace(">", "").trim();
        String cleanTo = toCall.replace("<", "").replace(">", "").trim();
        if (cleanTo.contains("/")) {
            return cleanTo.contains(cleanFrom);
        } else {
            return cleanFrom.equals(cleanTo);
        }
    }
    private int checkTargetCallMe(ArrayList<Ft8Message> messages) {
        int fromCount = 1;
        for (int i = messages.size() - 1; i >= 0; i--) {
            Ft8Message ft8Message = messages.get(i);
            if (ft8Message.getSequence() == sequential) continue;
            if (toCallsign == null) {
                continue;
            }
            if (GeneralVariables.checkIsMyCallsign(ft8Message.getCallsignTo())
                    && checkCallsignIsCallTo(ft8Message.getCallsignFrom(), toCallsign.callsign)) {
                return 0;
            }
            if (checkCallsignIsCallTo(ft8Message.getCallsignFrom(), toCallsign.callsign)) {
                fromCount++;
            }
        }
        return fromCount;
    }
    private int checkFunctionOrdFromMessages(ArrayList<Ft8Message> messages) {
        for (int i = messages.size() - 1; i >= 0; i--) {
            Ft8Message ft8Message = messages.get(i);
            if (ft8Message.getSequence() == sequential) continue;
            if (toCallsign == null) {
                continue;
            }
            String fromClean = ft8Message.getCallsignFrom();
            boolean isFromTarget = checkCallsignIsCallTo(fromClean, toCallsign.callsign)
                    || fromClean.isEmpty()
                    || fromClean.equals("...");

            if (GeneralVariables.checkIsMyCallsign(ft8Message.getCallsignTo()) && isFromTarget) {
                if (GeneralVariables.checkFun3(ft8Message.extraInfo)
                        || GeneralVariables.checkFun2(ft8Message.extraInfo)) {
                    receivedReport = getReportFromExtraInfo(ft8Message.extraInfo);
                    receiveTargetReport = receivedReport;
                    if (receivedReport == -100) {
                        receivedReport = ft8Message.report;
                    }
                }
                sendReport = messages.get(i).snr;

                int order = GeneralVariables.checkFunOrder(ft8Message);
                if (order != -1) return order;
            }
        }
        return -1;
    }


    private int getReportFromExtraInfo(String extraInfo) {
        if (extraInfo == null) return -100;
        String s = extraInfo.replace("R", "").trim();
        try {
            return Integer.parseInt(s);
        } catch (Exception e) {
            return -100;
        }
    }
    private boolean isExcludeMessage(Ft8Message msg) {
        return (activated && msg.getSequence() == sequential) || msg.band != GeneralVariables.band
                || GeneralVariables.checkIsExcludeCallsign(msg.callsignFrom);
    }
    private boolean checkCQMeOrFollowCQMessage(ArrayList<Ft8Message> messages) {
// 1. Priorité au correspondant actuel (TO: ME, pas 73)
        if (toCallsign != null && toCallsign.callsign != null) {
            String targetCall = toCallsign.callsign.replace("<", "").replace(">", "").trim();
            for (int i = messages.size() - 1; i >= 0; i--) {
                Ft8Message msg = messages.get(i);
                if (isExcludeMessage(msg)) continue;
                String fromCall = msg.getCallsignFrom();
                if (fromCall.isEmpty()) continue;
                String extra = msg.extraInfo != null ? msg.extraInfo : "";
                if (GeneralVariables.checkIsMyCallsign(msg.getCallsignTo())
                        && fromCall.equals(targetCall)
                        && !GeneralVariables.checkFun5(extra)) {
                    setTransmit(new TransmitCallsign(msg.i3, msg.n3, fromCall, msg.freq_hz,
                                    msg.getSequence(), msg.snr),
                            GeneralVariables.checkFunOrder(msg) + 1,
                            extra);
                    setActivated(true);
                    return true;
                }
            }
        }
// 2. Sinon, répondre à toute autre station qui m'appelle (TO: ME, pas 73)
        for (int i = messages.size() - 1; i >= 0; i--) {
            Ft8Message msg = messages.get(i);
            if (isExcludeMessage(msg)) continue;
            String fromCall = msg.getCallsignFrom();
            if (fromCall.isEmpty()) continue;
            String extra = msg.extraInfo != null ? msg.extraInfo : "";
            if (GeneralVariables.checkIsMyCallsign(msg.getCallsignTo())
                    && !GeneralVariables.checkFun5(extra)) {
                setTransmit(new TransmitCallsign(msg.i3, msg.n3, fromCall, msg.freq_hz,
                                msg.getSequence(), msg.snr),
                        GeneralVariables.checkFunOrder(msg) + 1,
                        extra);
                setActivated(true);
                return true;
            }
        }
// Si l'appel automatique n'est pas activé, on quitte
        if (!GeneralVariables.autoCallFollow) {
            return false;
        }
// Si un QSO est déjà en cours avec une cible valide, ne pas changer de cible
        if (toCallsign != null && toCallsign.haveTargetCallsign()) {
            return false;
        }
// 3. Recherche d'un CQ dans la liste des messages suivis
        for (int i = GeneralVariables.transmitMessages.size() - 1; i >= 0; i--) {
            Ft8Message msg = GeneralVariables.transmitMessages.get(i);
            if (msg.band != GeneralVariables.band) continue;
            if (isExcludeMessage(msg)) continue;
            String fromCall = msg.getCallsignFrom();
            if (fromCall == null || fromCall.isEmpty()) continue;
            if (msg.checkIsCQ()
                    && ((GeneralVariables.autoCallFollow && GeneralVariables.autoFollowCQ)
                    || GeneralVariables.callsignInFollow(fromCall))
                    && !GeneralVariables.checkQSLCallsign(fromCall)
                    && !GeneralVariables.checkIsMyCallsign(fromCall)) {
                resetTargetReport();
                setTransmit(new TransmitCallsign(msg.i3, msg.n3, fromCall, msg.freq_hz,
                        msg.getSequence(), msg.snr), 1, msg.extraInfo);
                setActivated(true);
                return true;
            }
        }
        return false;
    }
    public void updateQSlRecordList(int order, TransmitCallsign toCall) {
        if (toCall == null) return;
        if (toCall.callsign.equals("CQ")) return;
        QSLRecord record = GeneralVariables.qslRecordList.getRecordByCallsign(toCall.callsign);
        if (record == null) {
            toMaidenheadGrid = GeneralVariables.getGridByCallsign(toCallsign.callsign, databaseOpr);
            record = GeneralVariables.qslRecordList.addQSLRecord(new QSLRecord(
                    messageStartTime,
                    messageEndTime,
                    GeneralVariables.myCallsign,
                    GeneralVariables.getMyMaidenhead4Grid(),
                    toCallsign.callsign,
                    toMaidenheadGrid,
                    sentTargetReport != -100 ? sentTargetReport : sendReport,
                    receiveTargetReport != -100 ? receiveTargetReport : receivedReport,
                    "FT8",
                    GeneralVariables.band,
                    Math.round(GeneralVariables.getBaseFrequency())
            ));
        }
        switch (order) {
            case 1:
                record.setToMaidenGrid(toMaidenheadGrid);
                record.setSendReport(sentTargetReport != -100 ? sentTargetReport : sendReport);
                GeneralVariables.qslRecordList.deleteIfSaved(record);
                break;
            case 2:
            case 3:
                record.setSendReport(sentTargetReport != -100 ? sentTargetReport : sendReport);
                record.setReceivedReport(receiveTargetReport != -100 ? receiveTargetReport : receivedReport);
                GeneralVariables.qslRecordList.deleteIfSaved(record);
                break;
            case 4:
            case 5:
                if (!record.saved) {
                    doComplete();
                    record.saved = true;
                }
                break;
        }
    }
    public void parseMessageToFunction(ArrayList<Ft8Message> msgList) {
        if (GeneralVariables.myCallsign.length() < 3) {
            return;
        }
        if (msgList.size() == 0) return;
        if (activated && msgList.get(0).getSequence() == sequential) {
            return;
        }
        ArrayList<Ft8Message> messages = new ArrayList<>(msgList);
        int newOrder = checkFunctionOrdFromMessages(messages);
        if (newOrder != -1) {
            GeneralVariables.noReplyCount = 0;
        }
        updateQSlRecordList(newOrder, toCallsign);
        if (newOrder == 5
                || (functionOrder == 5 && newOrder == -1)
                || (functionOrder == 4 && newOrder == -1 && GeneralVariables.noReplyCount >= 2)
                || (functionOrder == 4 && checkTargetCallMe(messages) > 1)
                || (functionOrder == 4 && (GeneralVariables.noReplyCount > 20)
                && (GeneralVariables.noReplyLimit == 0))
        ) {
            resetToCQ();

            if (!GeneralVariables.autoCallFollow) {
                setActivated(false);
            } else {
                checkCQMeOrFollowCQMessage(messages);
            }
            setCurrentFunctionOrder(functionOrder);
            mutableFunctionOrder.postValue(functionOrder);
            return;
        }

        if (newOrder != -1) {
            if (newOrder == 1 || newOrder == 2) {
                resetTargetReport();
                generateFun();
            }

            // Si l'autre station envoie RR73 (newOrder == 4), on envoie 73 (functionOrder = 5)
            // Si l'autre station envoie R+Report (newOrder == 3), on envoie RR73 (functionOrder = 4)
            // Si l'autre station envoie Report (newOrder == 2), on envoie R+Report (functionOrder = 3)
            functionOrder = newOrder + 1;
            if (functionOrder > 5) {
                functionOrder = 5;
            }
            mutableFunctions.postValue(functionList);
            mutableFunctionOrder.postValue(functionOrder);
            setCurrentFunctionOrder(functionOrder);
            return;
        }

        if (functionOrder == 6) {
            checkCQMeOrFollowCQMessage(messages);
            return;
        }
        if (!messages.get(0).isWeakSignal) {
            GeneralVariables.noReplyCount++;
        }
        if ((GeneralVariables.noReplyCount > GeneralVariables.noReplyLimit) && (GeneralVariables.noReplyLimit > 0)) {
            if (!getNewTargetCallsign(messages)) {
                functionOrder = 6;
                if (toCallsign != null) toCallsign.callsign = "CQ";
            }
            generateFun();
            setCurrentFunctionOrder(functionOrder);
            mutableToCallsign.postValue(toCallsign);
            mutableFunctionOrder.postValue(functionOrder);
        }
    }

    public boolean getNewTargetCallsign(ArrayList<Ft8Message> messages)
    {
        if (toCallsign == null) return false;
        String currentTarget = toCallsign.callsign != null
                ? toCallsign.callsign.replace("<", "").replace(">", "").trim()
                : "";
        for (int i = messages.size() - 1; i >= 0; i--) {
            Ft8Message ft8Message = messages.get(i);
            if (ft8Message.band != GeneralVariables.band) {
                continue;
            }
            if (!ft8Message.checkIsCQ()) {
                continue;
            }
            String fromCall = ft8Message.getCallsignFrom();
            if (fromCall != null && !fromCall.isEmpty()
                    && !fromCall.equals(currentTarget)
                    && !GeneralVariables.checkQSLCallsign(fromCall)) {
                functionOrder = 1;
                toCallsign.callsign = fromCall;
                return true;
            }
        }
        return false;
    }
    public boolean isSynFrequency() {
        return GeneralVariables.synFrequency;
    }
    public boolean isActivated() {
        return activated;
    }
    public void setActivated(boolean activated) {
        this.activated = activated;
        if (!this.activated) {
            setTransmitting(false);
        }
        mutableIsActivated.postValue(activated);
    }
    public boolean isTransmitting() {
        return isTransmitting;
    }
    public void setTransmitting(boolean transmitting) {
        if (GeneralVariables.myCallsign.length() < 3 && transmitting) {
            ToastMessage.show(GeneralVariables.getStringFromResource(R.string.callsign_error));
            return;
        }
        if (!transmitting) {
            if (audioTrack != null) {
                if (audioTrack.getState() != AudioTrack.STATE_UNINITIALIZED) {
                    audioTrack.pause();
                }
                if (onDoTransmitted != null) {
                    onDoTransmitted.onAfterTransmit(getFunctionCommand(functionOrder), functionOrder);
                }
            }
        }
        mutableIsTransmitting.postValue(transmitting);
        isTransmitting = transmitting;
    }
    public void restTransmitting() {
        if (GeneralVariables.myCallsign.length() < 3) {
            return;
        }
        int i3 = GenerateFT8.checkI3ByCallsign(GeneralVariables.myCallsign);
        setTransmit(new TransmitCallsign(i3, 0, "CQ", UtcTimer.getNowSequential()),
                6, "");
    }
    public void resetTargetReport() {
        receiveTargetReport = -100;
        sentTargetReport = -100;
    }
    public void resetToCQ() {
        resetTargetReport();
        if (toCallsign == null) {
            int i3 = GenerateFT8.checkI3ByCallsign(GeneralVariables.myCallsign);
            setTransmit(new TransmitCallsign(i3, 0, "CQ", (UtcTimer.getNowSequential() + 1) % 2),
                    6, "");
        } else {
            functionOrder = 6;
            toCallsign.callsign = "CQ";
            mutableToCallsign.postValue(toCallsign);
            generateFun();
        }
    }
    public void setTimer_sec(int sec) {
        utcTimer.setTime_sec(sec);
    }
    public boolean isTransmitFreeText() {
        return transmitFreeText;
    }
    public void setFreeText(String freeText) {
        this.freeText = freeText;
    }
    public void setTransmitFreeText(boolean transmitFreeText) {
        this.transmitFreeText = transmitFreeText;
        if (transmitFreeText) {
            ToastMessage.show(GeneralVariables.getStringFromResource(R.string.trans_free_text_mode));
        } else {
            ToastMessage.show((GeneralVariables.getStringFromResource(R.string.trans_standard_messge_mode)));
        }
    }
    private static class DoTransmitRunnable implements Runnable {
        FT8TransmitSignal transmitSignal;
        public DoTransmitRunnable(FT8TransmitSignal transmitSignal) {
            this.transmitSignal = transmitSignal;
        }
        @SuppressLint("DefaultLocale")
        @Override
        public void run() {
            if (transmitSignal.functionOrder == 1 || transmitSignal.functionOrder == 2) {
                transmitSignal.messageStartTime = UtcTimer.getSystemTime();
            }
            if (transmitSignal.messageStartTime == 0) {
                transmitSignal.messageStartTime = UtcTimer.getSystemTime();
            }
            Ft8Message msg;
            if (transmitSignal.transmitFreeText) {
                msg = new Ft8Message("CQ", GeneralVariables.myCallsign, transmitSignal.freeText);
                msg.i3 = 0;
                msg.n3 = 0;
            } else {
                msg = transmitSignal.getFunctionCommand(transmitSignal.functionOrder);
            }
            msg.modifier = GeneralVariables.toModifier;
            if (transmitSignal.onDoTransmitted != null) {
                transmitSignal.onDoTransmitted.onBeforeTransmit(msg, transmitSignal.functionOrder);
            }
            transmitSignal.isTransmitting = true;
            transmitSignal.mutableIsTransmitting.postValue(true);
            transmitSignal.mutableTransmittingMessage.postValue(String.format(" (%.0fHz) %s",
                    GeneralVariables.getBaseFrequency(),
                    msg.getMessageText()));
            try {
                Thread.sleep(GeneralVariables.pttDelay);
            } catch (InterruptedException e) {
                e.printStackTrace();
            }
            transmitSignal.playFT8Signal(msg);
        }
    }
}