/*
 *
 *  Copyright 2026 Kamiel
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

package org.objectweb.asm.idea.plugin.view;

import com.intellij.openapi.project.Project;
import org.objectweb.asm.idea.plugin.common.FileTypeExtension;

/**
 * Displays a best-effort Kotlin translation of the ASMified (ASM builder) code, so it can be
 * pasted directly into a Kotlin source file without hand-translating Java syntax.
 */
public class KotlinifiedView extends ACodeView {

	public KotlinifiedView(final Project project) {
		super(project, FileTypeExtension.KOTLIN.getValue());
	}

	public static KotlinifiedView getInstance(Project project) {
		return project.getService(KotlinifiedView.class);
	}
}
