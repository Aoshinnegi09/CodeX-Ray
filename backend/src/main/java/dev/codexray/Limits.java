package dev.codexray;

import java.util.*;

final class Limits {
    private long bucket=-1;
    private final Map<String,Integer> counts=new HashMap<>();
    synchronized boolean permit(String key,int max,long now){
        long minute=now/60000;
        if(minute!=bucket){counts.clear();bucket=minute;}
        if(!counts.containsKey(key)&&counts.size()>=2048)return false;
        return counts.merge(key,1,Integer::sum)<=max;
    }
}