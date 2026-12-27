package cn.words;

import java.io.*;

final class LimitedImage {
    static final int LIMIT=1024*1024;
    static final class TooLarge extends IOException {}
    static byte[] read(InputStream input)throws IOException{
        if(input==null)throw new IOException();
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        byte[] buf=new byte[16384];
        int n;
        while((n=input.read(buf,0,Math.min(buf.length,LIMIT+1-bytes.size())))!=-1){
            if(n+bytes.size()>LIMIT)throw new TooLarge();
            bytes.write(buf,0,n);
        }
        return bytes.toByteArray();
    }
}
