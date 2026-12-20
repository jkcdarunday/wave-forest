package fm.waveforest;

import java.util.Locale;

record Station(String id, String name, String code, String region, double lat, double lon,
               String url, boolean hls, String tags) {
    String country() {
        return code.length()==2 ? new Locale("",code).getDisplayCountry(Locale.ENGLISH) : code;
    }
    String place() {
        return region.isEmpty() || region.equals(country()) ? country() : region+", "+country();
    }
    String source() {
        return id.startsWith("rg-") ? "Radio Garden" : id.equals("paradise") ? "Radio Paradise" : "Radio Browser";
    }
    static Station parse(String line) {
        String[] s=line.split("\t",-1);
        return new Station(s[0],s[1],s[2],s[3],Double.parseDouble(s[4]),Double.parseDouble(s[5]),s[6],s[7].equals("1"),s[8]);
    }
}
