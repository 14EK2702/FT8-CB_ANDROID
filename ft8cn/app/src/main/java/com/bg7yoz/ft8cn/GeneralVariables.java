package com.bg7yoz.ft8cn;

import android.annotation.SuppressLint;
import android.content.Context;
import android.util.Log;

import androidx.lifecycle.MutableLiveData;

import com.bg7yoz.ft8cn.callsign.CallsignDatabase;
import com.bg7yoz.ft8cn.connector.ConnectMode;
import com.bg7yoz.ft8cn.database.ControlMode;
import com.bg7yoz.ft8cn.database.DatabaseOpr;
import com.bg7yoz.ft8cn.ft8transmit.QslRecordList;
import com.bg7yoz.ft8cn.html.HtmlContext;
import com.bg7yoz.ft8cn.rigs.BaseRigOperation;
import com.bg7yoz.ft8cn.timer.UtcTimer;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class GeneralVariables {
    private static final String TAG = "GeneralVariables";
    public static String VERSION = BuildConfig.VERSION_NAME;
    public static String BUILD_DATE = BuildConfig.apkBuildTime;
    public static int MESSAGE_COUNT = 3000;
    public static boolean saveSWLMessage = false;
    public static boolean saveSWL_QSO = false;
    public static boolean enableCloudlog = false;
    public static boolean enablePskReporter = false;// Activer l'envoi sur PSK Reporter
    public static boolean enableQRZ = false;

    public static boolean deepDecodeMode = false;

    public static boolean audioOutput32Bit = true;
    public static int audioSampleRate = 12000;

    public static MutableLiveData<Float> mutableVolumePercent = new MutableLiveData<>();
    public static float volumePercent = 0.5f;

    public static int flexMaxRfPower = 10;
    public static int flexMaxTunePower = 10;

    private Context mainContext;
    public static CallsignDatabase callsignDatabase = null;

    public void setMainContext(Context context) {
        mainContext = context;
    }

    public static boolean isChina = true;
    public static boolean isTraditionalChinese = true;

    public static final Map<String, String> dxccMap = new HashMap<>();
    public static final Map<Integer, Integer> cqMap = new HashMap<>();
    public static final Map<Integer, Integer> ituMap = new HashMap<>();

    private static final Map<String, Integer> excludedCallsigns = new HashMap<>();

    public static synchronized void addExcludedCallsigns(String callsigns) {
        excludedCallsigns.clear();
        if (callsigns == null) return;
        String[] s = callsigns.toUpperCase().replace(" ", ",")
                .replace("|", ",")
                .replace("，", ",").split(",");
        for (String value : s) {
            if (value.length() > 0) {
                excludedCallsigns.put(value, 0);
            }
        }
    }

    public static synchronized boolean checkIsExcludeCallsign(String callsign) {
        if (callsign == null || callsign.trim().isEmpty()) {
            return false;
        }
        String cleanCall = callsign.replace("<", "").replace(">", "").trim().toUpperCase();
        String cbDivision = cleanCall.replaceAll("^([0-9]+).*", "$1");

        for (String key : excludedCallsigns.keySet()) {
            if (key == null || key.trim().isEmpty()) continue;
            String cleanKey = key.trim().toUpperCase();
            if (cleanKey.matches("^[0-9]+$") && !cbDivision.isEmpty()) {
                if (cbDivision.equals(cleanKey)) {
                    return true;
                }
            } else if (cleanCall.startsWith(cleanKey)) {
                return true;
            }
        }
        return false;
    }

    public static synchronized String getExcludeCallsigns() {
        StringBuilder calls = new StringBuilder();
        Iterator<String> iterator = excludedCallsigns.keySet().iterator();
        int i = 0;
        while (iterator.hasNext()) {
            String key = iterator.next();
            if (i == 0) {
                calls.append(key);
            } else {
                calls.append(",").append(key);
            }
            i++;
        }
        return calls.toString();
    }

    public static QslRecordList qslRecordList = new QslRecordList();

    @SuppressLint("StaticFieldLeak")
    private static GeneralVariables generalVariables = null;

    public static GeneralVariables getInstance() {
        if (generalVariables == null) {
            generalVariables = new GeneralVariables();
        }
        return generalVariables;
    }

    public static Context getMainContext() {
        return GeneralVariables.getInstance().mainContext;
    }

    public static MutableLiveData<String> mutableDebugMessage = new MutableLiveData<>();
    public static int QUERY_FREQ_TIMEOUT = 2000;
    public static int START_QUERY_FREQ_DELAY = 2000;

    public static final int DEFAULT_LAUNCH_SUPERVISION = 10 * 60 * 1000;
    private static String myMaidenheadGrid = "";
    public static MutableLiveData<String> mutableMyMaidenheadGrid = new MutableLiveData<>();

    public static int connectMode = ConnectMode.USB_CABLE;

    public static final Map<String, String> callsignAndGrids = new ConcurrentHashMap<>();

    public static String myCallsign = "";
    public static String toModifier = "";
    private static float baseFrequency = 1000;

    public static boolean simpleCallItemMode = false;

    public static boolean swr_switch_on = false;
    public static boolean alc_switch_on = false;

    public static MutableLiveData<Float> mutableBaseFrequency = new MutableLiveData<>();
    public static String cloudlogServerAddress = "";
    public static String cloudlogApiKey = "";
    public static String cloudlogStationID = "";
    public static String qrzApiKey = "";
    public static boolean synFrequency = false;
    public static int transmitDelay = 500;
    public static int pttDelay = 100;
    public static int civAddress = 0xa4;
    public static int baudRate = 19200;
    public static long band = 27265000;
    public static int serialDataBits = 8;
    public static int serialParity = 0;
    public static int serialStopBits = 1;
    public static int instructionSet = 0;
    public static int bandListIndex = -1;
    public static MutableLiveData<Integer> mutableBandChange = new MutableLiveData<>();
    public static int controlMode = ControlMode.VOX;
    public static int modelNo = 0;
    public static int launchSupervision = DEFAULT_LAUNCH_SUPERVISION;
    public static long launchSupervisionStart = UtcTimer.getSystemTime();
    public static int noReplyLimit = 0;

    public static int noReplyCount = 0;

    public static String icomIp = "255.255.255.255";
    public static int icomUdpPort = 50001;
    public static String icomUserName = "ic705";
    public static String icomPassword = "";

    public static boolean autoFollowCQ = true;
    public static boolean autoCallFollow = true;
    public static ArrayList<String> QSL_Callsign_list = new ArrayList<>();
    public static ArrayList<String> QSL_Callsign_list_other_band = new ArrayList<>();

    public static final ArrayList<String> followCallsign = new ArrayList<>();

    public static ArrayList<Ft8Message> transmitMessages = new ArrayList<>();

    public static void setMyMaidenheadGrid(String grid) {
        myMaidenheadGrid = grid;
        mutableMyMaidenheadGrid.postValue(grid);
    }

    public static String getMyMaidenheadGrid() {
        return myMaidenheadGrid;
    }

    public static float getBaseFrequency() {
        return baseFrequency;
    }

    public static void setBaseFrequency(float baseFrequency) {
        mutableBaseFrequency.postValue(baseFrequency);
        GeneralVariables.baseFrequency = baseFrequency;
    }

    public static String getCloudlogServerAddress() {
        return cloudlogServerAddress;
    }

    public static String getCloudlogStationID() {
        return cloudlogStationID;
    }

    public static String getCloudlogServerApiKey() {
        return cloudlogApiKey;
    }

    public static String getQrzApiKey() {
        return qrzApiKey;
    }

    @SuppressLint("DefaultLocale")
    public static String getBaseFrequencyStr() {
        return String.format("%.0f", baseFrequency);
    }

    public static String getCivAddressStr() {
        return String.format("%2X", civAddress);
    }

    public static String getTransmitDelayStr() {
        return String.valueOf(transmitDelay);
    }

    public static String getBandString() {
        return BaseRigOperation.getFrequencyAllInfo(band);
    }

    public static boolean checkQSLCallsign(String callsign) {
        if (callsign == null) return false;
        String clean = callsign.replace("<", "").replace(">", "").trim().toUpperCase();
        return QSL_Callsign_list.contains(clean);
    }

    public static boolean checkQSLCallsign_OtherBand(String callsign) {
        if (callsign == null) return false;
        String clean = callsign.replace("<", "").replace(">", "").trim().toUpperCase();
        return QSL_Callsign_list_other_band.contains(clean);
    }

    public static boolean checkIsMyCallsign(String callsign) {
        if (callsign == null || GeneralVariables.myCallsign == null || GeneralVariables.myCallsign.length() == 0) {
            return false;
        }
        String cleanCall = callsign.replace("<", "").replace(">", "").trim().toUpperCase();
        String temp = getShortCallsign(GeneralVariables.myCallsign.replace("<", "").replace(">", "").trim().toUpperCase());
        return !temp.isEmpty() && cleanCall.contains(temp);
    }

    public static String getShortCallsign(String callsign) {
        if (callsign == null) return "";
        if (callsign.contains("/")) {
            String[] temp = callsign.split("/");
            int max = 0;
            int max_index = 0;
            for (int i = 0; i < temp.length; i++) {
                if (temp[i].length() > max) {
                    max = temp[i].length();
                    max_index = i;
                }
            }
            return temp[max_index];
        } else {
            return callsign;
        }
    }

    public static boolean callsignInFollow(String callsign) {
        if (callsign == null) return false;
        String clean = callsign.replace("<", "").replace(">", "").trim().toUpperCase();
        return followCallsign.contains(clean);
    }
    public static void addQSLCallsign(String callsign) {
        if (callsign == null) return;
        String clean = callsign.replace("<", "").replace(">", "").trim().toUpperCase();
        if (!clean.isEmpty() && !checkQSLCallsign(clean)) {
            QSL_Callsign_list.add(clean);
        }
    }
    public static String getMyMaidenhead4Grid() {
        if (myMaidenheadGrid == null) return "";
        if (myMaidenheadGrid.length() > 4) {
            return myMaidenheadGrid.substring(0, 4);
        }
        return myMaidenheadGrid;
    }
    public static void resetLaunchSupervision() {
        launchSupervisionStart = UtcTimer.getSystemTime();
    }
    public static int launchSupervisionCount() {
        return (int) (UtcTimer.getSystemTime() - launchSupervisionStart);
    }
    public static boolean isLaunchSupervisionTimeout() {
        if (launchSupervision == 0) return false;
        return launchSupervisionCount() > launchSupervision;
    }
    public static int checkFunOrderByExtraInfo(String extraInfo) {
        if (extraInfo == null) return 1;
        if (checkFun5(extraInfo)) return 5;
        if (checkFun4(extraInfo)) return 4;
        if (checkFun3(extraInfo)) return 3;
        if (checkFun2(extraInfo)) return 2;
        if (checkFun1(extraInfo)) return 1;
        return -1;
    }
    public static int checkFunOrder(Ft8Message message) {
        if (message == null) return -1;
        if (message.checkIsCQ()) return 6;
        return checkFunOrderByExtraInfo(message.extraInfo);
    }
    public static boolean checkFun1(String extraInfo) {
        if (extraInfo == null) return true;
        String s = extraInfo.trim().toUpperCase();
        return (s.matches("[A-Z][A-Z][0-9][0-9]") && !s.equals("RR73"))
                || s.isEmpty();
    }
    public static boolean checkFun2(String extraInfo) {
        if (extraInfo == null) return false;
        String s = extraInfo.trim();
        if (s.length() < 2) {
            return false;
        }
        try {
            return Integer.parseInt(s) != 73;
        } catch (Exception e) {
            return false;
        }
    }
    public static boolean checkFun3(String extraInfo) {
        if (extraInfo == null) return false;
        String s = extraInfo.trim().toUpperCase();
        if (s.length() < 3) {
            return false;
        }
        if ((s.charAt(0) != 'R') || (s.charAt(1) == 'R')) {
            return false;
        }
        try {
            Integer.parseInt(s.substring(1));
            return true;
        } catch (Exception e) {
            return false;
        }
    }
    public static boolean checkFun4(String extraInfo) {
        if (extraInfo == null) return false;
        String s = extraInfo.trim().toUpperCase();
        return s.equals("RR73") || s.equals("RRR");
    }
    public static boolean checkFun5(String extraInfo) {
        if (extraInfo == null) return false;
        return extraInfo.trim().toUpperCase().equals("73");
    }
    public static int checkFun2_3(String extraInfo) {
        if (extraInfo == null) return -100;
        String s = extraInfo.trim().toUpperCase();
        if (s.equals("73")) return -100;
        if (s.matches("[R]?[+-]?[0-9]{1,2}")) {
            try {
                return Integer.parseInt(s.replace("R", ""));
            } catch (Exception e) {
                return -100;
            }
        }
        return -100;
    }
    public static boolean checkFun1_6(String extraInfo) {
        if (extraInfo == null) return false;
        String s = extraInfo.trim().toUpperCase();
        return s.matches("[A-Z][A-Z][0-9][0-9]") && !s.equals("RR73");
    }
    public static boolean checkFun4_5(String extraInfo) {
        if (extraInfo == null) return false;
        String s = extraInfo.trim().toUpperCase();
        return s.equals("RR73") || s.equals("RRR") || s.equals("73");
    }
    public static String getStringFromResource(int id) {
        if (getMainContext() != null) {
            return getMainContext().getString(id);
        } else {
            return "";
        }
    }
    public static void addDxcc(String dxccPrefix) {
        dxccMap.put(dxccPrefix, dxccPrefix);
    }
    public static boolean getDxccByPrefix(String dxccPrefix) {
        return dxccMap.containsKey(dxccPrefix);
    }
    public static void addCqZone(int cqZone) {
        cqMap.put(cqZone, cqZone);
    }
    public static boolean getCqZoneById(int cq) {
        return cqMap.containsKey(cq);
    }
    public static void addItuZone(int itu) {
        ituMap.put(itu, itu);
    }
    public static boolean getItuZoneById(int itu) {
        return ituMap.containsKey(itu);
    }
    public static MutableLiveData mutableNewGrid = new MutableLiveData<>();
    public static void addCallsignAndGrid(String callsign, String grid) {
        if (callsign != null && grid != null && grid.length() >= 4) {
            callsignAndGrids.put(callsign.replace("<", "").replace(">", ""), grid);
            mutableNewGrid.postValue(grid);
        }
    }
    public static boolean getCallsignHasGrid(String callsign) {
        if (callsign == null) return false;
        return callsignAndGrids.containsKey(callsign.replace("<", "").replace(">", ""));
    }
    public static boolean getCallsignHasGrid(String callsign, String grid) {
        if (callsign == null || grid == null) return false;
        String clean = callsign.replace("<", "").replace(">", "");
        if (!callsignAndGrids.containsKey(clean)) return false;
        String s = callsignAndGrids.get(clean);
        if (s == null) return false;
        return s.equals(grid);
    }
    public static String getGridByCallsign(String callsign, DatabaseOpr db) {
        if (callsign == null) return "";
        String s = callsign.replace("<", "").replace(">", "");
        if (getCallsignHasGrid(s)) {
            return callsignAndGrids.get(s);
        } else {
            if (db != null) db.getCallsignQTH(callsign);
            return "";
        }
    }
    public static String getCallsignAndGridToHTML() {
        StringBuilder result = new StringBuilder();
        int order = 0;
        for (String key : callsignAndGrids.keySet()) {
            order++;
            HtmlContext.tableKeyRow(result, order % 2 != 0, key, callsignAndGrids.get(key));
        }
        return result.toString();
    }
    public static synchronized void deleteArrayListMore(ArrayList list) {
        if (list.size() > GeneralVariables.MESSAGE_COUNT) {
            while (list.size() > GeneralVariables.MESSAGE_COUNT) {
                list.remove(0);
            }
        }
    }
    public static boolean isInteger(String str) {
        if (str != null && !"".equals(str.trim()))
            return str.matches("^[0-9]*$");
        else
            return false;
    }
    public enum AudioOutputBitMode {
        Float32,
        Int16
    }
    public static File getTempFile(Context context, String prefix, String suffix) {
        File tempDir = context.getExternalCacheDir();
        if (tempDir == null) {
            Log.e(TAG, "创建临时文件出错！无法获取临时目录");
            return null;
        }
        try {
            return File.createTempFile(prefix, suffix, tempDir);
        } catch (IOException e) {
            Log.e(TAG, "创建临时文件出错！" + e.getMessage());
            return null;
        }
    }
    public static void writeToFile(File file, String data) {
        FileOutputStream fileOutputStream = null;
        try {
            fileOutputStream = new FileOutputStream(file, true);
            fileOutputStream.write(data.getBytes());
            Log.e(TAG, "文件数据写入完成！");
        } catch (IOException e) {
            Log.e(TAG, String.format("写文件出错：%s", e.getMessage()));
        } finally {
            try {
                if (fileOutputStream != null) {
                    fileOutputStream.close();
                }
            } catch (IOException e) {
                Log.e(TAG, String.format("关闭写文件出错：%s", e.getMessage()));
            }
        }
    }
    public static File writeToTempFile(Context context, String prefix, String suffix, String data) {
        File file = getTempFile(context, prefix, suffix);
        if (file != null) {
            writeToFile(file, data);
            file.deleteOnExit();
        }
        return file;
    }
    public static boolean deleteDir(File dir) {
        if (dir == null) return false;
        if (dir.isDirectory()) {
            String[] children = dir.list();
            if (children != null) {
                for (String child : children) {
                    boolean success = deleteDir(new File(dir, child));
                    if (!success) {
                        return false;
                    }
                }
            }
        }
        return dir.delete();
    }
    public static void clearCache(Context context) {
        try {
            File dir = context.getExternalCacheDir();
            deleteDir(dir);
        } catch (Exception e) {
        }
    }
}