/*
 * Copyright 2026 Creative Scala
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package fps.incremental

import munit.ScalaCheckSuite

/** Extend this to check that an implementation has the same observable
  * behaviour as the model. Every step in the case study should pass it.
  */
abstract class SemanticsSuite(impl: Implementation) extends ScalaCheckSuite:
  property("get agrees with recomputing from scratch"):
    Program.agreesWithModel(impl)
