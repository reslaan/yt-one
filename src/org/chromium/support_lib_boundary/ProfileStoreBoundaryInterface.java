package org.chromium.support_lib_boundary;

import java.lang.reflect.InvocationHandler;
import java.util.List;

public interface ProfileStoreBoundaryInterface {
    InvocationHandler getOrCreateProfile(String name);

    List<String> getAllProfileNames();

    boolean deleteProfile(String name);
}
