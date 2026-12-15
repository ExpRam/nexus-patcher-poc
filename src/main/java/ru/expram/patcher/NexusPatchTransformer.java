package ru.expram.patcher;

import javassist.ClassPool;
import javassist.CtClass;
import javassist.LoaderClassPath;
import ru.expram.patcher.PATCHES.*;

import java.io.ByteArrayInputStream;
import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.IllegalClassFormatException;
import java.security.ProtectionDomain;
import java.util.HashMap;
import java.util.Map;

public class NexusPatchTransformer implements ClassFileTransformer {

    private static final String TRIAL_LICENSE_MANAGER_CLASS =
            "org.sonatype.licensing.trial.internal.DefaultTrialLicenseManager";
    private static final String OUTREACH_CLASS =
            "com.sonatype.nexus.plugins.outreach.internal.events.OutreachCapabilityBooter";
    private static final String USER_AGENT_CLASS =
            "org.sonatype.nexus.utils.httpclient.UserAgentGenerator";
    private static final String NEXUS_LICENSE_MANAGER_CLASS =
            "com.sonatype.nexus.licensing.ext.bootstrap.internal.NexusLicenseManager";
    private static final String LICENSE_SERVICE_CLASS =
            "com.sonatype.nexus.plugins.healthcheck.pro.internal.LicenseServiceImpl";
    private static final String EULA_SERVICE_CLASS =
            "com.sonatype.nexus.plugins.healthcheck.service.impl.EulaServiceImpl";

    private static final Map<String, Patch> PATCHES = Map.of(
            TRIAL_LICENSE_MANAGER_CLASS, new TrialLicenseManager(),
            OUTREACH_CLASS, new OutreachCapabilityBooter(),
            USER_AGENT_CLASS, new UserAgentGenerator(),
            NEXUS_LICENSE_MANAGER_CLASS, new NexusLicenseManager(),
            LICENSE_SERVICE_CLASS, new LicenseService(),
            EULA_SERVICE_CLASS, new HealthCheckEula()
    );

    @Override
    public byte[] transform(ClassLoader loader, String className, Class<?> classBeingRedefined, ProtectionDomain protectionDomain, byte[] classfileBuffer) throws IllegalClassFormatException {
        if (className == null) {
            return null;
        }

        return process(className.replace("/", "."), loader, classfileBuffer);
    }

    private byte[] process(String className, ClassLoader loader, byte[] classfileBuffer) {
        if(PATCHES.containsKey(className)) {
            System.out.printf("[*] Found patch for %s%n", className);
            Patch patch = PATCHES.get(className);
            ClassPool classPool = new ClassPool(true);

            if (loader != null) {
                classPool.insertClassPath(new LoaderClassPath(loader));
            }

            CtClass ctClass = null;
            try {
                ctClass = classPool.makeClass(
                        new ByteArrayInputStream(classfileBuffer)
                );

                byte[] result = patch.process(loader, classfileBuffer, classPool, ctClass);
                System.out.printf("[+] %s patched.%n", className);
                return result;
            } catch (Exception e) {
                System.out.printf("[-] Patch for %s failed%n", className);
                e.printStackTrace();
            } finally {
                if (ctClass != null) {
                    ctClass.detach();
                }
            }
        }

        return null;
    }

}
