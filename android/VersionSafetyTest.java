package dev.kanik.myleaner;
public final class VersionSafetyTest {
 public static void main(String[] args){
  VersionSafety.Release a=VersionSafety.parse("A","Story-v1.txt"),b=VersionSafety.parse("A","Story-v2.txt");
  if(!VersionSafety.pair(a,b))throw new AssertionError("explicit versions");
  if(VersionSafety.pair(a,VersionSafety.parse("B","Story-v2.txt")))throw new AssertionError("different folders");
  if(VersionSafety.pair(a,VersionSafety.parse("A","Other-v2.txt")))throw new AssertionError("different families");
  if(VersionSafety.pair(a,VersionSafety.parse("A","Story-v1.0.txt")))throw new AssertionError("same version");
  if(VersionSafety.parse("A","Invoice-2025.10.11.pdf")!=null||VersionSafety.parse("A","Story (1).txt")!=null||VersionSafety.parse("A","Story-1.2.txt")!=null)throw new AssertionError("ambiguous");
  if(VersionSafety.pair(VersionSafety.parse("A","App-1.0-arm64.zip"),VersionSafety.parse("A","App-2.0-x86.zip")))throw new AssertionError("variant");
  System.out.println("Native version safety tests passed");
 }
}
