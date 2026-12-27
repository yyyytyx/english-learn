package cn.words;

import java.util.*;

public class Check {
    public static void main(String[] args){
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
        System.out.println("Card checks passed");
    }
}
