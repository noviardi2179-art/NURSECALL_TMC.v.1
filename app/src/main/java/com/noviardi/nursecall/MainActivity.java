package com.noviardi.nursecall;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.net.Uri;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.webkit.*;
import android.view.View;
import android.view.WindowManager;
import android.print.PrintManager;
import android.print.PrintAttributes;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
 private WebView web, printView;
 private boolean smartSleeping=false;
 private float previousBrightness=-1f;
 private void setDim(boolean dim){if(smartSleeping==dim)return; WindowManager.LayoutParams a=getWindow().getAttributes(); if(dim){previousBrightness=a.screenBrightness;a.screenBrightness=0.01f;}else a.screenBrightness=previousBrightness;smartSleeping=dim;getWindow().setAttributes(a);}
 private void wakeFromInput(){if(!smartSleeping)return;setDim(false);web.evaluateJavascript("window.wakeNurseScreen && window.wakeNurseScreen()",null);}
 @Override public boolean dispatchKeyEvent(android.view.KeyEvent e){if(smartSleeping){wakeFromInput();return true;}return super.dispatchKeyEvent(e);}
 @Override public boolean dispatchTouchEvent(android.view.MotionEvent e){if(smartSleeping){wakeFromInput();return true;}return super.dispatchTouchEvent(e);}
 @Override public boolean dispatchGenericMotionEvent(android.view.MotionEvent e){if(smartSleeping){wakeFromInput();return true;}return super.dispatchGenericMotionEvent(e);}
 private ValueCallback<Uri[]> chooser;
 private final ExecutorService pool=Executors.newFixedThreadPool(8);
 private static final String HOME="file:///android_asset/index.html";
 @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); immersive();
 web=new WebView(this);setContentView(web); WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setMediaPlaybackRequiresUserGesture(false);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setAllowFileAccessFromFileURLs(false);s.setAllowUniversalAccessFromFileURLs(false);
 web.addJavascriptInterface(new Bridge(),"NativeNurse");
 web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}});
 web.setWebChromeClient(new WebChromeClient(){@Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){if(chooser!=null)chooser.onReceiveValue(null);chooser=cb;try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("audio/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,42);return true;}catch(Exception e){chooser=null;cb.onReceiveValue(null);return true;}}});
 web.loadUrl(HOME); web.postDelayed(()->immersive(),500); }
 private void immersive(){getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN); if(android.os.Build.VERSION.SDK_INT>=30){getWindow().setDecorFitsSystemWindows(false); android.view.WindowInsetsController c=getWindow().getInsetsController(); if(c!=null){c.hide(android.view.WindowInsets.Type.systemBars());c.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);}}else getWindow().getDecorView().setSystemUiVisibility(5894);}
 @Override public void onWindowFocusChanged(boolean f){super.onWindowFocusChanged(f);if(f)immersive();}
 @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==43&&c==RESULT_OK&&d!=null&&d.getData()!=null){Uri tree=d.getData();pool.execute(()->{String msg;try{msg=importAudio(tree)+" file audio diimpor";}catch(Exception e){msg="Impor gagal: "+e.getMessage();}final String result=msg;runOnUiThread(()->web.evaluateJavascript("audioImported("+JSONObject.quote(result)+")",null));});}if(r==42&&chooser!=null){chooser.onReceiveValue(c==RESULT_OK&&d!=null&&d.getData()!=null?new Uri[]{d.getData()}:null);chooser=null;}}
 private boolean privateIp(String ip){if(ip==null||!ip.matches("[0-9]{1,3}(\\.[0-9]{1,3}){3}"))return false;String[] a=ip.split("\\.");int[] n=new int[4];for(int i=0;i<4;i++){n[i]=Integer.parseInt(a[i]);if(n[i]>255)return false;}return n[0]==10||(n[0]==192&&n[1]==168)||(n[0]==172&&n[1]>=16&&n[1]<=31);}
 private String read(String ip)throws Exception{if(!privateIp(ip))throw new IOException("IP lokal tidak valid");URL u=new URL("http://"+ip+"/status");ConnectivityManager cm=(ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);Network local=null;for(Network n:cm.getAllNetworks()){NetworkCapabilities c=cm.getNetworkCapabilities(n);if(c!=null&&(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)||c.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET))){local=n; if(c.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))break;}}
 HttpURLConnection h=(HttpURLConnection)(local==null?u.openConnection(Proxy.NO_PROXY):local.openConnection(u,Proxy.NO_PROXY));try{h.setConnectTimeout(1500);h.setReadTimeout(1500);h.setInstanceFollowRedirects(false);h.setUseCaches(false);h.setRequestMethod("GET");if(h.getResponseCode()!=200)throw new IOException("HTTP "+h.getResponseCode());try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[2048];int k;while((k=in.read(buf))!=-1){if(out.size()+k>32768)throw new IOException("JSON terlalu besar");out.write(buf,0,k);}return new JSONObject(out.toString("UTF-8")).toString();}}finally{h.disconnect();}}
 private File audioFile(int slot){return new File(getFilesDir(),String.format(java.util.Locale.US,"Ringtone_%02d.mp3",slot));}
 private int importAudio(Uri tree)throws Exception {int count=0; String root=android.provider.DocumentsContract.getTreeDocumentId(tree); Uri children=android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree,root); try(android.database.Cursor c=getContentResolver().query(children,new String[]{android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME},null,null,null)){if(c==null)return 0;while(c.moveToNext()){for(int slot=1;slot<=3;slot++){if(!audioFile(slot).getName().equalsIgnoreCase(c.getString(1)))continue; File tmp=new File(getFilesDir(),"audio-import.tmp"); try(InputStream in=getContentResolver().openInputStream(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree,c.getString(0)));OutputStream out=new FileOutputStream(tmp)){byte[] b=new byte[8192];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>5000000)throw new IOException("Audio terlalu besar");out.write(b,0,n);}} if(!tmp.renameTo(audioFile(slot)))throw new IOException("Gagal menyimpan audio");count++;}}}return count;}
 public class Bridge {
 @JavascriptInterface public void setSmartSleep(boolean dim){runOnUiThread(()->setDim(dim));}
 @JavascriptInterface public void chooseAudioFolder(){runOnUiThread(()->{try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE),43);}catch(Exception e){web.evaluateJavascript("audioImported('Pemilih folder tidak tersedia')",null);}});}
 @JavascriptInterface public String audioData(int slot){if(slot<1||slot>3)return "";File f=audioFile(slot);if(!f.exists())return "";try(FileInputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return "data:audio/mpeg;base64,"+android.util.Base64.encodeToString(out.toByteArray(),android.util.Base64.NO_WRAP);}catch(Exception e){return "";}}

 @JavascriptInterface public void request(String id,String ip){if(!id.matches("[0-9]{1,12}"))return;pool.execute(()->{String data="",error="";try{data=read(ip);}catch(Exception e){error=e.getMessage()==null?"Koneksi gagal":e.getMessage();}final String js="window.nativeResult("+JSONObject.quote(id)+","+JSONObject.quote(data)+","+JSONObject.quote(error)+")";runOnUiThread(()->{if(!isFinishing())web.evaluateJavascript(js,null);});});}
 @JavascriptInterface public void printReport(String name,String text){runOnUiThread(()->{if(printView!=null)printView.destroy();printView=new WebView(MainActivity.this);printView.setWebViewClient(new WebViewClient(){boolean done=false;@Override public void onPageFinished(WebView v,String url){if(done)return;done=true;PrintManager pm=(PrintManager)getSystemService(PRINT_SERVICE);pm.print(name,v.createPrintDocumentAdapter(name),new PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());}});printView.loadDataWithBaseURL(null,"<html><meta charset='utf-8'><style>pre{white-space:pre-wrap;font:12pt sans-serif}</style><pre>"+android.text.TextUtils.htmlEncode(text)+"</pre></html>","text/html","UTF-8",null);});}
 }
 @Override protected void onDestroy(){pool.shutdownNow();if(printView!=null)printView.destroy();web.destroy();super.onDestroy();}
}
