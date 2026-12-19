package org.winehq.wine;

import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.os.SystemClock;
import java.io.File;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.json.JSONException;
import org.json.JSONObject;

/** One-shot v67 PCM sink. Only Windows synthesizes samples. No microphone or network. */
final class CrystalDriftAudio implements Runnable {
    private static final int RATE=24000, SAMPLES=600, RECORD=16+2*SAMPLES, LIMIT=4000;
    private final File file;
    private volatile boolean stopped, paused;
    private volatile int blocks, shots, hits, peak, head, heldHead, underruns, longestBacklog;
    private volatile boolean held, resumed;
    private volatile String error="";

    CrystalDriftAudio(File scratch) {
        file=new File(scratch,"prefix/drive_c/drift67.pcm");
    }

    void start() { new Thread(this,"CrystalDriftPCM").start(); }
    void pause(boolean value) { paused=value; }
    void close() { stopped=true; }

    @Override public void run() {
        AudioTrack track=null;
        try {
            if (!file.isFile() || !file.getCanonicalFile().equals(file.getAbsoluteFile()))
                throw new IOException("missing private PCM file");
            int min=AudioTrack.getMinBufferSize(RATE,AudioFormat.CHANNEL_OUT_MONO,AudioFormat.ENCODING_PCM_16BIT);
            if (min<=0) throw new IOException("unsupported output format");
            track=new AudioTrack.Builder()
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(Math.max(min,4*SAMPLES*2))
                    .setTransferMode(AudioTrack.MODE_STREAM).build();
            if (track.getState()!=AudioTrack.STATE_INITIALIZED) throw new IOException("uninitialized track");
            track.setVolume(0.65f);
            try (RandomAccessFile input=new RandomAccessFile(file,"r")) {
                stream(input,track);
            }
        } catch (IOException bad) {
            error="PCM stream: "+bad.getMessage();
        } catch (RuntimeException unavailable) {
            error="Android output: "+unavailable.getClass().getSimpleName();
        } finally {
            if (track!=null) track.release();
        }
    }

    private void stream(RandomAccessFile input,AudioTrack track) throws IOException {
        byte[] record=new byte[RECORD];
        ByteBuffer data=ByteBuffer.wrap(record).order(ByteOrder.LITTLE_ENDIAN);
        short[] pcm=new short[SAMPLES];
        boolean playing=false;
        long stillSince=0;
        int offset=SAMPLES;
        while (!stopped) {
            head=track.getPlaybackHeadPosition();
            underruns=track.getUnderrunCount();
            if (paused) {
                if (playing) {
                    track.pause();
                    playing=false;
                    stillSince=0;
                }
                long now=SystemClock.uptimeMillis();
                if (stillSince==0 || heldHead!=head) { heldHead=head; stillSince=now; }
                if (head>0 && now-stillSince>=500 && track.getPlayState()==AudioTrack.PLAYSTATE_PAUSED)
                    held=true;
                SystemClock.sleep(10);
                continue;
            }
            if (!playing && blocks>=3) { track.play(); playing=true; }
            if (held && head>heldHead+RATE/2) resumed=true;
            if (offset==SAMPLES) {
                long bytes=input.length();
                if (bytes>LIMIT*RECORD || bytes<input.getFilePointer()) throw new IOException("length");
                int pending=(int)((bytes-input.getFilePointer())/RECORD);
                if (pending==0) { SystemClock.sleep(4); continue; }
                longestBacklog=Math.max(longestBacklog,pending);
                input.readFully(record);
                data.rewind();
                if (data.getShort()!=0x4367 || data.getShort()!=blocks) throw new IOException("sequence");
                int fired=data.getShort(), scored=data.getShort(), flags=data.getShort();
                if (data.getShort()!=SAMPLES || data.getShort()!=RATE || data.getShort()!=1
                        || fired<shots || fired>shots+1 || scored<hits || scored>fired
                        || flags!=((fired>shots ? 1 : 0)|(scored>hits ? 2 : 0)))
                    throw new IOException("packet");
                data.asShortBuffer().get(pcm);
                int max=peak;
                for (short sample:pcm) max=Math.max(max,Math.abs((int)sample));
                peak=max;
                shots=fired;
                hits=scored;
                offset=0;
            }
            int n=track.write(pcm,offset,SAMPLES-offset,AudioTrack.WRITE_NON_BLOCKING);
            if (n<0) throw new IOException("write "+n);
            if (n==0) { SystemClock.sleep(3); continue; }
            offset+=n;
            if (offset==SAMPLES) blocks++;
        }
    }

    void checkpoint(JSONObject row) throws JSONException {
        row.put("pcmBlocks",blocks).put("pcmShots",shots).put("pcmHits",hits).put("pcmPeak",peak)
                .put("pcmHead",head).put("pcmPause",held).put("pcmResume",resumed)
                .put("pcmHeldHead",heldHead).put("pcmUnderruns",underruns).put("pcmBacklog",longestBacklog)
                .put("pcmError",error);
    }

    static boolean report(JSONObject row,StringBuilder out) {
        int head=row.optInt("pcmHead"), hits=row.optInt("pcmHits"), shots=row.optInt("pcmShots");
        String failure=row.optString("pcmError","no checkpoint");
        out.append("Windows PCM 24 kHz mono blocks / peak: ").append(row.optInt("pcmBlocks"))
                .append(" / ").append(row.optInt("pcmPeak"))
                .append("\nAudio shots / hits: ").append(shots).append(" / ").append(hits)
                .append("\nAndroid playback frames at pause / latest: ").append(row.optInt("pcmHeldHead")).append(" / ").append(head)
                .append("\nPlayback paused / resumed: ").append(row.optBoolean("pcmPause")).append(" / ").append(row.optBoolean("pcmResume"))
                .append("\nUnderruns / max pending blocks: ").append(row.optInt("pcmUnderruns")).append(" / ").append(row.optInt("pcmBacklog"))
                .append("\nPCM error: ").append(failure.isEmpty() ? "none" : failure.replaceAll("/[^ ]+","[path]"))
                .append("\nPlayback counters cannot verify audible output.\n");
        return failure.isEmpty() && head>=RATE*39 && row.optInt("pcmPeak")>0
                && shots>=3 && hits>row.optInt("pauseHits") && row.optBoolean("pcmPause") && row.optBoolean("pcmResume");
    }
}
