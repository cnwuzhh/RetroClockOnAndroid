package dev.retro.clock;

public class ReleaseVersionTest {
    public static void main(String[] args){
        assert ReleaseVersion.newer("1.10","1.9");
        assert ReleaseVersion.newer("2.0","1.99.99");
        assert ReleaseVersion.newer("1.3.1","1.3");
        assert !ReleaseVersion.newer("1.3.0","1.3");
        assert !ReleaseVersion.newer("1.3","1.3");
        assert !ReleaseVersion.newer("1.2","1.3");
        for(String invalid:new String[]{"1.3-beta","../1.3","1","1.2.3.4","","1.999999999"}){
            try { ReleaseVersion.parse(invalid); throw new AssertionError(invalid); }
            catch(IllegalArgumentException expected){}
        }
        System.out.println("Release version checks passed");
    }
}
