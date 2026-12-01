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

object PushPullImplementation extends Implementation:
  type Signal[A] = PushPull.Signal[A]
  type State[A] = PushPull.State[A]

  def state[A](value: A): State[A] = PushPull.Signal(value)
  def get[A](signal: Signal[A]): A = signal.get
  def set[A](state: State[A], value: A): Unit = state.set(value)
  def map[A, B](signal: Signal[A])(f: A => B): Signal[B] = signal.map(f)
  def product[A, B](left: Signal[A], right: Signal[B]): Signal[(A, B)] =
    left.product(right)

class PushPullSuite extends SemanticsSuite(PushPullImplementation):
  property("does no more work than EagerCaching"):
    Program.doesNoMoreWorkThan(
      PushPullImplementation,
      EagerCachingImplementation
    )

  property("does exactly the same work as LazyCaching"):
    // Both recompute a node only when it is read and an upstream root has
    // changed since it was last computed. The difference is in how they find
    // out: LazyCaching walks upstream on every get, PushPull is told on set.
    Prop.forAll(Program.genProgram) { program =>
      val pushPull = Program.run(PushPullImplementation)(program)
      val lazyCaching = Program.run(LazyCachingImplementation)(program)
      pushPull.steps.map(_.work) == lazyCaching.steps.map(_.work) &&
      pushPull.setupWork == lazyCaching.setupWork
    }

  property("set and setup do no work"):
    Prop.forAll(Program.genProgram) { program =>
      val result = Program.run(PushPullImplementation)(program)
      result.setupWork == 0 &&
      result.steps.zip(program.actions).forall {
        case (step, _: Action.Set) => step.work == 0
        case _                     => true
      }
    }

  test("no glitch below a diamond"):
    // Root 0 feeds nodes 1 and 2, which are combined in node 3
    val program = Program(
      roots = List(1),
      nodes = List(
        Node.Map(0, Fn1.Add(1)),
        Node.Map(0, Fn1.Times(2)),
        Node.Combine(1, 2, Fn2.Plus)
      ),
      actions = List(Action.Get(3), Action.Set(0, 5), Action.Get(3))
    )
    val result = Program.run(PushPullImplementation)(program)
    assertEquals(result.values, List(4, 16))
    // Each node computes once per change. EagerCaching does 4 on the set.
    assertEquals(result.steps.map(_.work), List(3, 0, 3))

  test("unread nodes are never computed"):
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
    // EagerCaching does 3 at setup and 3 on each set
    assertEquals(Program.run(PushPullImplementation)(program).totalWork, 0)
