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

import org.scalacheck.Prop

object EagerCachingImplementation extends Implementation:
  type Signal[A] = EagerCaching.Signal[A]
  type State[A] = EagerCaching.State[A]

  def state[A](value: A): State[A] = EagerCaching.Signal(value)
  def get[A](signal: Signal[A]): A = signal.get
  def set[A](state: State[A], value: A): Unit = state.set(value)
  def map[A, B](signal: Signal[A])(f: A => B): Signal[B] = signal.map(f)
  def product[A, B](left: Signal[A], right: Signal[B]): Signal[(A, B)] =
    left.product(right)

class EagerCachingSuite extends SemanticsSuite(EagerCachingImplementation):
  property("get does no work"):
    Prop.forAll(Program.genProgram) { program =>
      val result = Program.run(EagerCachingImplementation)(program)
      result.steps.zip(program.actions).forall {
        case (step, _: Action.Get) => step.work == 0
        case _                     => true
      }
    }

  test("set recomputes nodes that are never read"):
    // A chain of three nodes below the root, and we only ever read the root
    val program = Program(
      roots = List(1),
      nodes = List(
        Node.Map(0, Fn1.Add(1)),
        Node.Map(1, Fn1.Add(1)),
        Node.Map(2, Fn1.Add(1))
      ),
      actions = List(Action.Set(0, 2), Action.Get(0), Action.Set(0, 3))
    )
    val result = Program.run(EagerCachingImplementation)(program)
    assertEquals(result.setupWork, 3)
    assertEquals(result.steps.map(_.work), List(3, 0, 3))
    // LazyCaching does no work at all on this program
    assertEquals(
      Program.run(LazyCachingImplementation)(program).totalWork,
      0
    )

  test("depth-first propagation recomputes below a diamond more than once"):
    // Root 0 feeds nodes 1 and 2, which are combined in node 3
    val program = Program(
      roots = List(1),
      nodes = List(
        Node.Map(0, Fn1.Add(1)),
        Node.Map(0, Fn1.Times(2)),
        Node.Combine(1, 2, Fn2.Plus)
      ),
      actions = List(Action.Set(0, 5), Action.Get(3))
    )
    val result = Program.run(EagerCachingImplementation)(program)
    assertEquals(result.values, List(16))
    // Nodes 1 and 2 each recompute once, and node 3 recomputes after each of
    // them. The first time it combines one new input with one old one: a
    // glitch. Recomputing in topological order would do 3.
    assertEquals(result.steps.map(_.work), List(4, 0))
