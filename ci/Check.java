package cn.words;

import java.util.*;
import java.io.*;

public class Check {
    public static void main(String[] args)throws Exception{
        Card c=new Card(Card.EXAMPLE+"\n词组: bloom again | 再度绽放\n释义：花");
        assert c.phrases.size()==2 && c.meanings.size()==2;
        try{new Card("单词: test");throw new AssertionError();}catch(IllegalArgumentException expected){}
        assert Card.age(7).equals("一周内") && Card.age(8).equals("一个月内");
        assert Card.age(91).equals("一年内") && Card.age(366).equals("一年以上");
        List<Long> pool=new ArrayList<>();
        for(long i=0;i<30;i++)pool.add(i);
        Set<Long> seen=new HashSet<>();
        for(int n:new int[]{10,15,5}){
            List<Long> drawn=Card.draw(pool,n,new ArrayList<>());
            assert drawn.size()==n;
            for(long id:drawn)assert seen.add(id);
            pool.removeAll(drawn);
        }
        assert seen.size()==30;
        for(int n:new int[]{1048575,1048576,1048577}){
            try{
                byte[] actual=LimitedImage.read(new ByteArrayInputStream(new byte[n]));
                assert n<=1048576 && actual.length==n;
            }catch(LimitedImage.TooLarge ex){assert n>1048576;}
        }
        pool.clear();
        for(long i=0;i<10000;i++)pool.add(i);
        assert new HashSet<>(Card.draw(pool,10000,Collections.emptyList())).size()==10000;
        System.out.println("Card checks passed");
    }
}
