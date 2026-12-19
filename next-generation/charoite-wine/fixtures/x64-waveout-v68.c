/* v68 WinMM playback probe. No files, Java mixer or microphone.
 * 180 = completed buffer and closed device. Audibility needs a listener.
 * 181..189 = no device, event, open, prepare, submit, timeout, early
 * completion, unprepare, close. A loader failure precedes these codes. */
#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <mmsystem.h>

enum { RATE=48000, SLOT=RATE/2, NOTE=RATE*3/8 };
static short pcm[3*SLOT*2];
static WAVEHDR header;
static WAVEFORMATEX format={WAVE_FORMAT_PCM,2,RATE,RATE*4,4,16,0};

static void synthesize(void)
{
    static const int hz[3]={440,660,880};
    for (int n=0;n<3;n++) {
        int phase=0;
        for (int i=0;i<NOTE;i++) {
            int ramp=i<NOTE-1-i ? i : NOTE-1-i;
            if (ramp>480) ramp=480;
            int triangle=(phase<RATE/2 ? phase : RATE-phase)-RATE/4;
            short sample=(short)(triangle*ramp/1440);
            int k=2*(n*SLOT+i);
            pcm[k]=pcm[k+1]=sample;
            phase=(phase+hz[n])%RATE;
        }
    }
}

static UINT probe(void)
{
    if (!waveOutGetNumDevs()) return 181;
    synthesize();
    HANDLE event=CreateEventW(NULL,FALSE,FALSE,NULL);
    if (!event) return 182;
    HWAVEOUT output=NULL;
    UINT result=183;
    if (waveOutOpen(&output,WAVE_MAPPER,&format,(DWORD_PTR)event,0,CALLBACK_EVENT)) goto done;
    header.lpData=(LPSTR)pcm;
    header.dwBufferLength=sizeof(pcm);
    result=184;
    if (waveOutPrepareHeader(output,&header,sizeof(header))) goto close_device;
    result=185;
    ULONGLONG start=GetTickCount64();
    if (!waveOutWrite(output,&header,sizeof(header))) {
        result=186;
        /* CALLBACK_EVENT also signals open. Require the real completion flag. */
        while (GetTickCount64()-start<6000) {
            if (WaitForSingleObject(event,100)==WAIT_FAILED) break;
            if (header.dwFlags & WHDR_DONE) {
                result=GetTickCount64()-start>=1200 ? 180 : 187;
                break;
            }
        }
        if (result!=180) waveOutReset(output);
    }
    if (waveOutUnprepareHeader(output,&header,sizeof(header)) && result==180) result=188;
close_device:
    if (waveOutClose(output)) return result==180 ? 189 : result;
done:
    CloseHandle(event);
    return result;
}

void entry(void) { ExitProcess(probe()); }
