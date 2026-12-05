package app.onightquiet.mobile

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.media.MediaMetadata
import android.media.session.*
import android.os.*
import android.provider.Settings
import android.view.*
import android.widget.*

open class Panel : Activity() {
 private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
 private val handler = Handler(Looper.getMainLooper())
 private val paper = Color.rgb(239,249,245)
 private val muted = Color.rgb(174,202,193)
 private lateinit var toggle: Switch
 private lateinit var status: TextView
 private lateinit var reading: TextView
 private lateinit var meter: ProgressBar
 private lateinit var track: TextView
 private lateinit var artist: TextView
 private lateinit var access: Button
 private var starting = false
 private fun dp(n:Int)=(resources.displayMetrics.density*n+.5f).toInt()
 private fun authorized()=Settings.Secure.getString(contentResolver,"enabled_notification_listeners").orEmpty().split(":").any { ComponentName.unflattenFromString(it)==ComponentName(this,MediaAccess::class.java) }
 private fun startMonitor(){
  starting=true
  val i=Intent(this, Monitor::class.java)
  try { if(Build.VERSION.SDK_INT>=26) startForegroundService(i) else startService(i) }
  catch(e:RuntimeException){starting=false;Toast.makeText(this,"无法开始监听",Toast.LENGTH_LONG).show()}
  handler.postDelayed({starting=false},1500)
 }
 override fun onRequestPermissionsResult(code:Int,p:Array<String>,r:IntArray){
  super.onRequestPermissionsResult(code,p,r)
  if(code==41 && r.firstOrNull()==PackageManager.PERMISSION_GRANTED) startMonitor()
  else if(code==41) Toast.makeText(this,"需要麦克风权限才能监听",Toast.LENGTH_LONG).show()
 }
 private val update=object:Runnable { override fun run(){
  toggle.isChecked=Monitor.running || starting
  status.text=Monitor.status
  val db=Monitor.level
  reading.text=if(db==null) "— dBFS" else "%.1f dBFS".format(db)
  meter.progress=db?.toInt()?.plus(90)?.coerceIn(0,90) ?: 0
  val ok=authorized()
  access.visibility=if(ok) View.GONE else View.VISIBLE
  val c=if(ok) runCatching { (getSystemService(MEDIA_SESSION_SERVICE) as MediaSessionManager).getActiveSessions(ComponentName(this@Panel,MediaAccess::class.java)).firstOrNull { it.packageName=="com.spotify.music" } }.getOrNull() else null
  val m=c?.metadata
  track.text=m?.getString(MediaMetadata.METADATA_KEY_TITLE) ?: if(!ok) "尚未授权媒体访问" else if(c==null) "没有 Spotify 播放会话" else "暂无歌名"
  artist.text=if(c==null) "先在 Spotify 播放一首歌，再暂停。" else listOfNotNull(m?.getString(MediaMetadata.METADATA_KEY_ARTIST),when(c.playbackState?.state){PlaybackState.STATE_PLAYING->"播放中";PlaybackState.STATE_PAUSED->"已暂停";else->"等待播放"}).joinToString(" · ")
  handler.postDelayed(this,500)
 }}
 override fun onResume(){super.onResume();handler.post(update)}
 override fun onPause(){handler.removeCallbacks(update);super.onPause()}
 override fun onCreate(b:Bundle?){super.onCreate(b)
  val root=LinearLayout(this).apply{orientation=1}
  val scroll=ScrollView(this).apply{setBackgroundColor(Color.rgb(19,39,39));addView(root)}
  scroll.setOnApplyWindowInsetsListener { _,i -> root.setPadding(dp(20),dp(12)+i.systemWindowInsetTop,dp(20),dp(20)+i.systemWindowInsetBottom);i }
  setContentView(scroll)
  fun label(s:String,size:Int,bold:Boolean=false)=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(if(bold) paper else muted);if(bold)setTypeface(null,Typeface.BOLD);root.addView(this)}
  fun section(s:String){label(s,16,true).setPadding(0,dp(20),0,dp(5))}
  label("夜间静听",28,true)
  toggle=Switch(this).apply{text="夜间自动监听";textSize=20f;setTextColor(paper);minHeight=dp(52);root.addView(this)
   setOnClickListener{if(isChecked){if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)startMonitor() else requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),41)}
    else {starting=false;stopService(Intent(this@Panel,Monitor::class.java))}}
  }
  status=label("未监听",16)
  section("麦克风实时电平")
  reading=label("— dBFS",26,true)
  meter=ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{max=90;root.addView(this)}
  val threshold=label("",16)
  fun thresholdText(v:Int){threshold.text="触发阈值   ${v} dBFS"}
  val initial=prefs.getInt("level",-35);thresholdText(initial)
  SeekBar(this).apply{max=89;progress=initial+90;contentDescription="调整触发阈值";minimumHeight=dp(42);root.addView(this);setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
   override fun onProgressChanged(bar:SeekBar,v:Int,user:Boolean){thresholdText(v-90);if(user)prefs.edit().putInt("level",v-90).apply()}
   override fun onStartTrackingTouch(bar:SeekBar){};override fun onStopTrackingTouch(bar:SeekBar){}
  })}
  label("越接近 0 越响。未采样时显示 —。",14)
  val duration=Button(this)
  fun refreshDuration(){duration.text="持续超阈值时间　"+prefs.getInt("triggerSeconds",3)+" 秒"}
  root.addView(duration);refreshDuration()
  duration.setOnClickListener{
   val picker=NumberPicker(this).apply{minValue=1;maxValue=60;value=prefs.getInt("triggerSeconds",3).coerceIn(1,60);wrapSelectorWheel=false}
   AlertDialog.Builder(this).setTitle("持续超阈值时间（秒）").setView(picker).setNegativeButton("取消",null).setPositiveButton("保存"){_,_->
    picker.clearFocus();prefs.edit().putInt("triggerSeconds",picker.value).apply();refreshDuration()
   }.show()
  }
  label("声音连续达到阈值才会触发播放，中途安静会重新计时。",14)
  section("Spotify")
  track=label("",20,true);artist=label("",15)
  access=Button(this).apply{text="授权 Spotify 媒体访问";root.addView(this);setOnClickListener{startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))}}
  label("自动播放满 5 分钟后等到曲终暂停，最长 20 分钟。",14)
  section("监听时段")
  val row=LinearLayout(this);root.addView(row)
  for((key,def,name) in listOf(Triple("start",22,"开始"),Triple("end",7,"结束"))){
   val button=Button(this);row.addView(button,LinearLayout.LayoutParams(0,-2,1f));fun refresh(){button.text="%s %02d:00".format(name,prefs.getInt(key,def))};refresh()
   button.setOnClickListener{val choices=(0..23).map{"%02d:00".format(it)}.toTypedArray();AlertDialog.Builder(this).setTitle(name+"时间").setSingleChoiceItems(choices,prefs.getInt(key,def)){dialog,v->
    val other=if(key=="start")prefs.getInt("end",7) else prefs.getInt("start",22)
    if(v==other)Toast.makeText(this,"开始和结束时间不能相同",Toast.LENGTH_SHORT).show() else {prefs.edit().putInt(key,v).apply();refresh();dialog.dismiss()}
   }.show()}
  }
 }
}
