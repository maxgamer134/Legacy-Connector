import org.junit.platform.launcher.*; import org.junit.platform.launcher.core.*; import org.junit.platform.launcher.listeners.*; import org.junit.platform.engine.discovery.DiscoverySelectors;
public class JcTest { public static void main(String[] a){ var b=LauncherDiscoveryRequestBuilder.request(); for(String c:a) b.selectors(DiscoverySelectors.selectClass(c));
 var l=new SummaryGeneratingListener(); LauncherFactory.create().execute(b.build(),l); var s=l.getSummary();
 for(var f:s.getFailures()){ System.out.println("FAIL "+f.getTestIdentifier().getDisplayName()+": "+f.getException()); var st=f.getException().getStackTrace(); for(int i=0;i<Math.min(6,st.length);i++) System.out.println("    "+st[i]); }
 System.out.println("jc tests: found "+s.getTestsFoundCount()+" ok "+s.getTestsSucceededCount()+" failed "+s.getTestsFailedCount()+" skipped "+s.getTestsSkippedCount()); System.exit(s.getTotalFailureCount()==0&&s.getTestsFoundCount()>0?0:1); } }
