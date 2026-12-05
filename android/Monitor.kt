package app.onightquiet.mobile
import android.app.*
import android.content.*
import android.media.*
import android.media.session.*
import android.os.*
import android.service.notification.NotificationListenerService
import java.util.Calendar
import kotlin.math.*
class MediaAccess:NotificationListenerService()
class Monitor:Service(){
 companion object {@Volatile var status="未监听"; @Volatile var running=false; @Volatile var level:Double?=null}
 @Volatile private var active=false
 private var worker:Thread?=null
 override fun onBind(i:Intent?)=null
 override fun onStartCommand(i:Intent?,flags:Int,id:Int):Int{
 val nm=getSystemService(NOTIFICATION_SERVICE) as NotificationManager
 val builder=if(Build.VERSION.SDK_INT>=26){nm.createNotificationChannel(NotificationChannel("monitor","夜间监听",NotificationManager.IMPORTANCE_LOW));Notification.Builder(this,"monitor")}else Notification.Builder(this)
 val open=PendingIntent.getActivity(this,0,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
 startForeground(3,builder.setSmallIcon(android.R.drawable.ic_btn_speak_now).setContentTitle("夜间静听正在运行").setContentText("点击管理或停止监听").setContentIntent(open).setOngoing(true).build())
 if(!active){running=true;status="正在启动";active=true;worker=Thread{monitor()}.also{it.start()}}
 return START_NOT_STICKY
 }
 override fun onDestroy(){active=false;worker?.interrupt();super.onDestroy()}
 private fun monitor(){
 var mic:AudioRecord?=null;var owned:MediaController?=null;var until=0L;var loud=0L;var cooldown=0L
 var lastSong:String?=null;var lastPosition=-1L
 val prefs=getSharedPreferences("settings",0);val buffer=ShortArray(2048)
 fun release(){mic?.release();mic=null;level=null;loud=0}
 fun pause(){val c=owned;owned=null;c?.transportControls?.pause()}
 try{while(active){
 val now=SystemClock.elapsedRealtime()
 val player=owned
 if(player!=null){
  val state=player.playbackState
  val meta=player.metadata
  val song=meta?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)?.takeIf{it.isNotBlank()} ?: meta?.getString(MediaMetadata.METADATA_KEY_TITLE)?.let{it+"|"+meta.getString(MediaMetadata.METADATA_KEY_ARTIST)}
  val position=state?.position ?: -1L
  val changed=song!=null && lastSong!=null && song!=lastSong
  val restarted=lastPosition>5000 && position in 0L..1000L && lastPosition-position>5000
  if(now>=until && (changed || restarted || now-until>=900000)){
   pause(); cooldown=now+60000
  }else if(now>=until && (state?.state==PlaybackState.STATE_PAUSED || state?.state==PlaybackState.STATE_STOPPED)){
   owned=null; cooldown=now+60000
  }else{
   if(song!=null)lastSong=song
   if(position>=0)lastPosition=position
   status=if(now<until) "Spotify 播放中，距离等待曲终还有 "+((until-now)/1000)+" 秒" else "已满 5 分钟，等待曲终"
   Thread.sleep(200);continue
  }
 }
 val h=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);val s=prefs.getInt("start",22);val e=prefs.getInt("end",7)
 if(!(if(s>e) h>=s||h<e else h>=s&&h<e)){release();status="等待夜间时段";Thread.sleep(1000);continue}
 if(mic==null){val size=AudioRecord.getMinBufferSize(16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT);require(size>0);mic=AudioRecord(MediaRecorder.AudioSource.MIC,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,max(size,8192));mic!!.startRecording()}
 val n=mic!!.read(buffer,0,buffer.size);check(n>0);var sum=0.0;for(j in 0 until n){val x=buffer[j]/32768.0;sum+=x*x}
 val db=10*log10(max(sum/n,1e-12));level=db;status=when { now<cooldown -> "监听中 · 触发冷却"; db>=prefs.getInt("level",-35) -> "监听中 · 声音超过阈值"; else -> "监听中 · 环境安静" }
 if(now<cooldown||db<prefs.getInt("level",-35)){loud=0;continue}
 if(loud==0L)loud=now
 val seconds=prefs.getInt("triggerSeconds",3).coerceIn(1,60)
 status="持续超阈值 "+((now-loud)/1000)+" / "+seconds+" 秒"
 if(now-loud>=seconds*1000L){loud=0;cooldown=now+60000
 val manager=getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager
 val c=manager.getActiveSessions(ComponentName(this,MediaAccess::class.java)).firstOrNull{it.packageName=="com.spotify.music"}
 if(c?.playbackState?.state==PlaybackState.STATE_PAUSED){c.transportControls.play();owned=c;lastSong=null;lastPosition=-1L;until=SystemClock.elapsedRealtime()+300000;release()}
 else {status="请先在 Spotify 播放并暂停一首歌";Thread.sleep(1500)}
 }
 }}catch(_:InterruptedException){}catch(e:Exception){status=if(e is SecurityException)"权限不足，请授权后重新开始" else "监听失败："+e.javaClass.simpleName}
 finally{runCatching{pause()};release();if(!active)status="已停止";active=false;running=false;stopSelf()}
 }
}
