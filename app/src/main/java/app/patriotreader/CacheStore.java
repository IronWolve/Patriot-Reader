package app.patriotreader;

import java.io.*;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import org.json.JSONObject;

final class CacheStore {
    private final File root;
    private volatile long limit=64L*1024*1024;
    CacheStore(File root){this.root=root;root.mkdirs();}
    static String hash(String s)throws Exception{
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(s.getBytes("UTF-8"));StringBuilder b=new StringBuilder();
        for(byte v:digest)b.append(String.format("%02x",v&255));return b.toString();
    }
    synchronized JSONObject get(String key) {
        try{
            File f=new File(root,hash(key)+".json");if(!f.isFile()||f.length()>4L*1024*1024)return null;
            JSONObject obj=new JSONObject(new String(Files.readAllBytes(f.toPath()),"UTF-8"));
            if(System.currentTimeMillis()-obj.optLong("savedAt")>7L*24*60*60*1000){f.delete();return null;}
            return obj;
        }catch(Exception ignored){return null;} // A corrupt/unavailable cache is a miss.
    }
    synchronized void put(String key,JSONObject data) {
        try{
            JSONObject value=new JSONObject().put("data",data).put("savedAt",System.currentTimeMillis()).put("cached",false);
            byte[] bytes=value.toString().getBytes("UTF-8");if(bytes.length>4*1024*1024||bytes.length>limit)return;
            File target=new File(root,hash(key)+".json"),temp=new File(root,hash(key)+".tmp");
            Files.write(temp.toPath(),bytes);Files.move(temp.toPath(),target.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);trim();
        }catch(Exception ignored){} // Optional persistence must never discard fresh content.
    }
    synchronized long size(){return size(root.listFiles());}
    private long size(File[] files){long sum=0;if(files!=null)for(File f:files)sum+=f.length();return sum;}
    synchronized void setLimit(long bytes){limit=bytes;trim();}
    private void trim(){
        File[] files=root.listFiles();long bytes=size(files);
        if(bytes<=limit)return;
        Arrays.sort(files,Comparator.comparingLong(File::lastModified));
        for(File file:files){if(bytes<=limit)break;long stored=file.length();if(file.delete())bytes-=stored;}
    }
    synchronized long clear(){
        File[] files=root.listFiles();if(files==null)return root.exists()?-1:0;
        for(File file:files)file.delete();
        File[] remaining=root.listFiles();return remaining==null?-1:size(remaining);
    }
}
