(ns gloamroot.garden-test-neoforge
  "Every public function in gloamroot.garden-test is a test. On Fabric, GardenTest.java lists them one by one."
  (:require [gloamroot.garden-test])
  (:import (java.util.function Consumer)
           (net.minecraft.core Registry)
           (net.minecraft.core.registries BuiltInRegistries Registries)
           (net.minecraft.gametest.framework FunctionGameTestInstance TestData TestEnvironmentDefinition)
           (net.minecraft.resources Identifier ResourceKey)
           (net.minecraft.world.level Level)
           (net.minecraft.world.level.block Rotation)
           (net.neoforged.neoforge.event RegisterGameTestsEvent)))

(set! *warn-on-reflection* true)

(def ^:private max-ticks "As long as the slowest needs, which grows trees. The rest are done sooner." 12000)

(defn- id ^Identifier [path] (Identifier/fromNamespaceAndPath "gloamroot_test" (str path)))

(defn- function-key ^ResourceKey [test] (ResourceKey/create Registries/TEST_FUNCTION (id test)))

(defn- tests [] (into {} (filter (comp :arglists meta val)) (ns-publics 'gloamroot.garden-test)))

(defn register-functions! []
  (doseq [[test run] (tests)]
    (Registry/register BuiltInRegistries/TEST_FUNCTION (function-key test) (reify Consumer (accept [_ helper] (run helper))))))

(defn register-tests! [^RegisterGameTestsEvent event]
  (let [surroundings (.registerEnvironment event (id "ordinary") ^"[Lnet.minecraft.gametest.framework.TestEnvironmentDefinition;"
                                           (make-array TestEnvironmentDefinition 0))]
    (doseq [test (keys (tests))]
      (.registerTest event (id test)
                     (FunctionGameTestInstance. (function-key test)
                                                (TestData. surroundings Level/OVERWORLD (id "empty") max-ticks 0 true Rotation/NONE
                                                           false 1 1 false 32))))))
