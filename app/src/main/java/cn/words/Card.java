package cn.words;

import java.util.*;
import java.util.regex.*;

final class Card {
    static final String TEMPLATE="单词：\n音标：\n释义：\n词组：\n例句：\n助记：";
    static final String EXAMPLE="单词：bloom\n音标：/bluːm/\n释义：v. 开花，绽放\n词组：in full bloom | 盛开\n例句：The garden is in full bloom. | 花园里百花盛开。\n助记：想象花瓣在阳光下舒展。";
    static final Pattern LINE=Pattern.compile("^(单词|音标|释义|词组|例句|助记)\\s*[:：](.*)$");
    long id,at;
    boolean star,picture,example,known;
    String raw,word="",ipa="",note="";
    final List<String> meanings=new ArrayList<>(), phrases=new ArrayList<>(), sentences=new ArrayList<>();
    String searchKey;
    Card(String name,String definitions){
        word=name;
        Collections.addAll(meanings,definitions.split("\n"));
        searchKey=(name+" "+definitions).toLowerCase(Locale.ROOT);
    }
    Card(String text){
        raw=text;
        int index=0;
        boolean continuation=false;
        for(String line:text.split("\\r?\\n")){
            index++;
            if(line.trim().isEmpty()) continue;
            Matcher m=LINE.matcher(line.trim());
            String prefix="第 "+index+" 行：";
            if(!m.matches()){
                if(continuation && Character.isWhitespace(line.charAt(0))){note+="\n"+line.trim();continue;}
                throw new IllegalArgumentException(prefix+"请检查字段名与冒号");
            }
            String k=m.group(1),v=m.group(2).trim();
            continuation=false;
            if(v.isEmpty())continue;
            switch(k){
                case "单词": if(!word.isEmpty())throw new IllegalArgumentException(prefix+"单词重复");word=v;break;
                case "音标": if(!ipa.isEmpty())throw new IllegalArgumentException(prefix+"音标重复");ipa=v;break;
                case "释义": meanings.add(v);break;
                case "助记": if(!note.isEmpty())throw new IllegalArgumentException(prefix+"助记重复");note=v;continuation=true;break;
                default:
                    if(v.startsWith("|"))throw new IllegalArgumentException(prefix+"缺少英文");
                    (k.equals("词组")?phrases:sentences).add(v);
            }
        }
        if(word.isEmpty()||meanings.isEmpty())throw new IllegalArgumentException("请填写单词和中文释义");
    }
    static String age(int days){
        if(days<=0)return "今天";
        if(days<=3)return new String[]{"今天","一天前","两天前","三天前"}[days];
        return days<=7?"一周内":days<=30?"一个月内":days<=90?"三个月内":days<=365?"一年内":"一年以上";
    }
    static long day(long time){return (time+TimeZone.getDefault().getOffset(time))/86400000L;}
    String age(){return at==0?"":age((int)(day(System.currentTimeMillis())-day(at)));}
    static ArrayList<Long> draw(List<Long> pool,int count,List<Long> previous){
        ArrayList<Long> order=new ArrayList<>(pool);
        Collections.shuffle(order);
        if(order.size()>1 && order.subList(0,count).equals(previous))Collections.swap(order,0,1);
        return new ArrayList<>(order.subList(0,count));
    }
}
