/*
 *
 *  Copyright 2011 Cédric Champeau
 *
 *  Licensed under the Apache License, Version 2.0 (the "License");
 *  you may not use this file except in compliance with the License.
 *  You may obtain a copy of the License at
 *
 *  http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 * /
 */

package org.objectweb.asm.idea.plugin.config;
/**
 * Created by IntelliJ IDEA.
 * User: cedric
 * Date: 18/01/11
 * Time: 19:51
 * Updated by: Kamiel
 */

import com.intellij.openapi.application.ApplicationManager;
import com.intellij.openapi.components.PersistentStateComponent;
import com.intellij.openapi.components.Service;
import com.intellij.openapi.components.State;
import com.intellij.openapi.components.Storage;
import com.intellij.util.xmlb.XmlSerializerUtil;
import org.objectweb.asm.idea.plugin.common.Constants;

/**
 * Application-level persisted settings for the plugin. Registered as a light service via the
 * {@link Service} annotation, so no plugin.xml entry is needed.
 */
@Service(Service.Level.APP)
@State(name = Constants.COMPONENT_NAME, storages = @Storage("ASMBytecodeViewer.xml"))
public final class ASMPluginComponent implements PersistentStateComponent<ApplicationConfig> {

    private ApplicationConfig applicationConfig = new ApplicationConfig();

    public static ASMPluginComponent getInstance() {
        return ApplicationManager.getApplication().getService(ASMPluginComponent.class);
    }

    @Override
    public ApplicationConfig getState() {
        return applicationConfig;
    }

    @Override
    public void loadState(final ApplicationConfig state) {
        XmlSerializerUtil.copyBean(state, applicationConfig);
    }

    // Property methods
    public static ApplicationConfig getApplicationConfig() {
        return getInstance().applicationConfig;
    }

}
