package dev.smpassistant;

import java.util.*;

public final class Logic {
    private Logic() {}
    public static List<String> candidates(String query, Collection<String> names) {
        String q = query.strip().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) return List.of();
        var exact = names.stream().filter(n -> n.equalsIgnoreCase(q)).distinct().sorted().toList();
        if (!exact.isEmpty()) return exact;
        var partial = names.stream().filter(n -> n.toLowerCase(Locale.ROOT).contains(q)).distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
        if (!partial.isEmpty()) return partial;
        if (q.length() < 3) return List.of();
        return names.stream().filter(n -> distance(q,n.toLowerCase(Locale.ROOT)) <= 1).distinct().sorted(String.CASE_INSENSITIVE_ORDER).toList();
    }
    static int distance(String a, String b) {
        int[] row = new int[b.length()+1];
        for(int j=0;j<row.length;j++) row[j]=j;
        for(int i=1;i<=a.length();i++){
            int prev=row[0]; row[0]=i;
            for(int j=1;j<=b.length();j++){
                int old=row[j]; row[j]=Math.min(Math.min(row[j]+1,row[j-1]+1),prev+(a.charAt(i-1)==b.charAt(j-1)?0:1)); prev=old;
            }
        }
        return row[b.length()];
    }
    public static String direction(double dx, double dz, float yaw) {
        if(Math.hypot(dx,dz)<0.5) return "here";
        double relative=Math.toDegrees(Math.atan2(-dx,dz))-yaw;
        relative=((relative+180)%360+360)%360-180;
        if(Math.abs(relative)<45) return "ahead";
        if(Math.abs(relative)>135) return "behind you";
        return relative>0?"to your right":"to your left";
    }
    public static String cardinal(double dx,double dz){
        if(Math.hypot(dx,dz)<0.5)return "here";
        return Math.abs(dx)>Math.abs(dz)?(dx>0?"east":"west"):(dz>0?"south":"north");
    }
}
