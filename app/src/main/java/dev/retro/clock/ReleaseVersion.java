package dev.retro.clock;

final class ReleaseVersion {
    static int[] parse(String value) {
        if (!value.matches("[0-9]{1,6}(\\.[0-9]{1,6}){1,2}"))
            throw new IllegalArgumentException("Expected major.minor[.patch]");
        String[] pieces=value.split("\\.");
        int[] result=new int[3];
        for (int i=0;i<pieces.length;i++) result[i]=Integer.parseInt(pieces[i]);
        return result;
    }

    static boolean newer(String candidate,String current) {
        int[] a=parse(candidate), b=parse(current);
        for(int i=0;i<3;i++) if(a[i]!=b[i]) return a[i]>b[i];
        return false;
    }
}
