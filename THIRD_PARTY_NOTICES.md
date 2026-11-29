# Third-party notices

Moonga's original source is BSD-2-Clause; see LICENSE. Third-party software remains under its own license. Original dependency jars and the bundled runtime's legal files must be preserved in binary distributions.

## RuneLite

Source: https://github.com/runelite/runelite

BSD 2-Clause License

Copyright (c) 2016-2017, Adam <Adam@sigterm.info>
All rights reserved.

Redistribution and use in source and binary forms, with or without modification, are permitted provided that the following conditions are met:

* Redistributions of source code must retain the above copyright notice, this list of conditions and the following disclaimer.
* Redistributions in binary form must reproduce the above copyright notice, this list of conditions and the following disclaimer in the documentation and/or other materials provided with the distribution.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

## Other dependencies

Login Character Selector packages ASM 9.7.1 (ASM and ASM Tree), under the BSD-3-Clause license. The upstream copyright/license notice is in `licenses/ASM.txt` in source and `META-INF/ASM-LICENSE.txt` in the plugin JAR. Source: https://asm.ow2.io/.

The Gradle build resolves RuneLite's transitive dependencies, including Gson, Guava, Guice, logging and native graphics libraries. Their original jar files retain bundled LICENSE/NOTICE files. The build includes `dependency-inventory.txt` and extracted dependency license/notice resources alongside the distribution; consult them for the exact artifact versions and notices in that build.

Windows packages include the selected Java 11 runtime with its original LICENSE, release and legal files. Eclipse Temurin is distributed under OpenJDK's GPLv2 with Classpath Exception and additional notices; consult the bundled runtime's legal directory.

WiX is build tooling and is not part of Moonga's source or plugin hub. Its bootstrap components, when embedded in an installer by jpackage, retain the upstream WiX licensing terms. See https://github.com/wixtoolset/wix3.

RuneScape and Jagex names and game assets belong to their respective owners. This source repository does not bundle player credentials or copied game-cache assets.
