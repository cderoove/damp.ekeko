(ns 
  ^{:doc "Test suite for Ekeko JDT relations on Java syntax newer than Java 8,
          and on enums and records that implement an interface."}
  test.damp.ekeko.modernjava
  (:refer-clojure :exclude [== type declare])
  (:require 
    [clojure.core.logic :as l]
    [test.damp [ekeko :as test]]
    [damp.ekeko]
    [damp.ekeko.jdt 
     [astnode :as astnode]
     [ast :as ast]
     [aststructure :as aststructure]])
  (:import [org.eclipse.jdt.core.dom ASTNode ASTVisitor AbstractTypeDeclaration AnonymousClassDeclaration MethodDeclaration SimpleType])
  (:use clojure.test))

(def modernproject "TestCase-ModernJava")

(defn- declaring-name
  "Name of the type that declares the given method, or :anonymous."
  [^MethodDeclaration m]
  (let [parent (.getParent m)]
    (if (instance? AnonymousClassDeclaration parent)
      :anonymous
      (str (.getName ^AbstractTypeDeclaration parent)))))

(deftest
  ^{:doc "An unbound kind ranges over the kinds of newer Java versions too."}
  ast-unbound-kind
  (let [kinds (set (map first (damp.ekeko/ekeko [?kind] (l/fresh [?node] (ast/ast ?kind ?node)))))]
    (doseq [kind [:RecordDeclaration :SwitchExpression :TextBlock :RecordPattern :GuardedPattern 
                  :TypePattern :PatternInstanceofExpression :EnumDeclaration :LambdaExpression]]
      (is (contains? kinds kind)))))

(defn- visited-nodes
  "All nodes of the given compilation unit, according to the JDT."
  [^ASTNode cu]
  (let [nodes (atom [])]
    (.accept cu (proxy [ASTVisitor] [true]
                  (preVisit [n] (swap! nodes conj n))))
    @nodes))

(deftest
  ^{:doc "An unbound kind enumerates every node exactly once, with its own kind. 
          Only the names within types are left out, as Ekeko considers simple types as a whole."}
  ast-unbound-kind-complete
  (let [found (damp.ekeko/ekeko [?kind ?node] (ast/ast ?kind ?node))
        expected (remove (fn [^ASTNode n] (instance? SimpleType (.getParent n)))
                         (mapcat (fn [[cu]] (visited-nodes cu))
                                 (damp.ekeko/ekeko [?cu] (ast/ast :CompilationUnit ?cu))))]
    (is (= (count expected) (count found)))
    (is (= (set expected) (set (map second found))))
    (is (every? (fn [[kind node]] (= kind (astnode/ekeko-keyword-for-class-of node))) found))))

(deftest
  ^{:doc "The members of the implicit class of a compact source file can be navigated to."}
  implicit-type
  (is (= ["main"]
         (map (fn [[m]] (str (.getName ^MethodDeclaration m)))
              (damp.ekeko/ekeko [?m] 
                (l/fresh [?type]
                  (ast/ast :ImplicitTypeDeclaration ?type)
                  (ast/child :bodyDeclarations ?type ?m)))))))

(deftest
  ^{:doc "Record declarations are among the declarations."}
  ast-declaration-record
  (is (= 1 (count (damp.ekeko/ekeko [?r] (ast/ast|declaration :RecordDeclaration ?r))))))

(deftest
  ^{:doc "The JDT describes the properties of all kinds."}
  node-classes-properties
  (is (every? some? (vals (astnode/property-descriptors-per-node-class)))))

(deftest
  ^{:doc "The components of a record pattern can be navigated to."}
  record-pattern-children
  (is (= [["Square" "double side"]]
         (map (partial map str)
              (damp.ekeko/ekeko [?type ?component] 
                (l/fresh [?pattern]
                  (ast/ast :RecordPattern ?pattern)
                  (ast/child :patternType ?pattern ?type)
                  (ast/child :patterns ?pattern ?component)))))))

(deftest
  ^{:doc "Methods of enums, records and anonymous classes can override a method of an interface."}
  overrides
  (is (= {["Shape" "Circle"] 1 ["Shape" "Square"] 1 ["Shape" "Unit"] 1 ["Shape" :anonymous] 2 ["Unit" :anonymous] 1}
         (frequencies
           (map (fn [[m o]] [(declaring-name m) (declaring-name o)])
                (damp.ekeko/ekeko [?m ?o] (aststructure/methoddeclaration-methoddeclaration|overrides ?m ?o)))))))

(deftest
  ^{:doc "Calls through an interface can target methods of enums and records."}
  invocation-targets
  (is (= {["s.area()" "Shape"] 1 ["s.area()" "Circle"] 1 ["s.area()" "Square"] 1 ["s.area()" "Unit"] 1 ["s.area()" :anonymous] 2
          ["u.area()" "Unit"] 1 ["u.area()" :anonymous] 1}
         (frequencies
           (map (fn [[i m]] [(str i) (declaring-name m)])
                (damp.ekeko/ekeko [?i ?m] (aststructure/methodinvocation-methoddeclaration ?i ?m)))))))

(deftest
  test-suite
  (test/against-project-named modernproject false
    (fn []
      (ast-unbound-kind)
      (ast-unbound-kind-complete)
      (implicit-type)
      (ast-declaration-record)
      (node-classes-properties)
      (record-pattern-children)
      (overrides)
      (invocation-targets))))

(defn 
  test-ns-hook 
  [] 
  (test/with-ekeko-disabled test-suite))
