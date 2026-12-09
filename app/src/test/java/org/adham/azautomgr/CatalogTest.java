package org.adham.azautomgr;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public final class CatalogTest {
    @Test
    public void everyAppHasUniqueIdentityAndPinnedCertificate() {
        Set<String> keys = new HashSet<>();
        Set<String> packages = new HashSet<>();
        for (AppSpec spec : Catalog.apps()) {
            assertTrue(spec.key, keys.add(spec.key));
            assertTrue(spec.packageName, packages.add(spec.packageName));
            assertTrue(spec.signingCertSha256.matches("[A-Fa-f0-9]{64}"));
            assertTrue(spec.manifestAsset.endsWith(".json"));
            assertTrue(spec.latestReleaseApi().startsWith("https://api.github.com/repos/"));
        }
        assertEquals(3, Catalog.apps().size());
    }
}
