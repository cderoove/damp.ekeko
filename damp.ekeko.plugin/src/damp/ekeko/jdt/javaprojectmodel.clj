(ns 
 ^{:doc "Central point of access to JavaProjectModel instances managed by the EkekoModel for reification relations."
    :author "Coen De Roover"}
  damp.ekeko.jdt.javaprojectmodel
  (:require [damp.ekeko [ekekomodel :as ekekomodel]])
  (:import 
    [damp.ekeko JavaProjectModel EkekoModel]
    [org.eclipse.core.resources IProject]
    [org.eclipse.jdt.core JavaCore IJavaProject IPackageFragmentRoot IPackageFragment ICompilationUnit IField IMember IMethod IJavaElement IType ITypeHierarchy]
    [org.eclipse.jdt.core.dom ASTNode AbstractTypeDeclaration CompilationUnit EnumConstantDeclaration EnumDeclaration IBinding TypeDeclaration MethodDeclaration IMethodBinding 
     AnonymousClassDeclaration MethodInvocation SuperMethodInvocation ClassInstanceCreation ConstructorInvocation
     SuperConstructorInvocation ITypeBinding]
    ))


;; Ekeko Java Projects
;; -------------------

(defn 
  java-project-models
  "Returns all JavaProjectModel instances that are to be queried.
   Subset of (queried-project-models), which is itself 
   a subset of (all-project-models)."
  []
  (filter (fn [project-model] (instance? JavaProjectModel project-model))
          (ekekomodel/queried-project-models)))


(defn 
  ekeko-javaprojects
  "Returns all IJavaProject instances that have the Ekeko nature enabled."
  []
  (map (fn [model] (.getJavaProject model))
       (java-project-models)))

(defn
  javaprojectmodel-for-astnode
  "Returns the JavaProjectModel to which the given ASTNode belongs."
  [node]
  (let [cu (.getRoot ^ASTNode node)]
    (when-let [el (.getJavaElement ^CompilationUnit cu)]
      (when-let [ijp (.getJavaProject el)]
        (.getJavaProjectModel ^EkekoModel (damp.ekeko.ekekomodel/ekeko-model) ijp)))))

; IJavaProject
; ------------

(defn 
  project-as-javaproject
  "Returns the IJavaProject for given IProject."
  [^IProject project]
  (when (.isNatureEnabled project (JavaCore/NATURE_ID))
    (JavaCore/create project)))


(defn 
  javaproject-name
  "Returns the name of the given IJavaProject."
  [^IJavaProject project]
  (.getName ^IProject (.getProject project)))

;Packages within an IJavaProject
;-------------------------------

(defn 
  javaproject-packagefragmentroots
  "Returns the package fragment roots for the given IJavaProject."
  [^IJavaProject project]
  (.getAllPackageFragmentRoots project))

(defn 
  packagefragmentroot-binary?
  "Succeeds for package fragment roots that originate from a binary."
  [^IPackageFragmentRoot pr]
  (= IPackageFragmentRoot/K_BINARY (.getKind pr)))

(defn 
  packagefragmentroot-source?
  "Succeeds for package fragment roots that originate from source."
  [^IPackageFragmentRoot pr]
  (= IPackageFragmentRoot/K_SOURCE (.getKind pr)))

(defn 
  packagefragmentroot-fragments
  "Returns the package fragments in the given package fragment root."
  [^IPackageFragmentRoot pr]
  (.getChildren pr))

(defn
  packagefragmentroot-has-subpackages?
  "Succeeds for package fragments that have subpackages."
  [^IPackageFragment p]
  (.hasSubpackages p))

(defn packagefragment-name
  "Returns the name of the give package fragment."
  [^IPackageFragment p]
  (.getElementName p))


;; Mappings between IBinding / IJavaElement / ASTNode 
;; --------------------------------------------------

(defn 
  icu-to-ast
  "Returns the CompilationUnit ASTNode (i.e., the complete abstract syntax tree)
   for the given ICompilationUnit instance (i.e., a IJavaElement),
   provided ICompilationUnit resides in JavaProject managed by the EkekoModel."
  [icu]
  (.getCompilationUnit
    (.getJavaProjectModel (ekekomodel/ekeko-model) (.getJavaProject icu))
    icu))

(defn 
  declaration-to-ielement 
  "Returns the IJavaElement corresponding to the given ASTNode."
  [t]
  (-> t .resolveBinding .getJavaElement))

(defn-
  cu-declaration-for-key
  [^CompilationUnit cu ^String key]
  (.findDeclaringNode
    ^CompilationUnit cu
    ^String key))

(defn-
  icu-declaration-for-key
  [^ICompilationUnit icu ^String key]
  (cu-declaration-for-key (icu-to-ast icu) key))

(declare itype-to-declaration)

(defn-
  enumconstant-itype-to-declaration
  "Returns the AnonymousClassDeclaration for the given IType if it is the class body of an enum constant, 
   nil otherwise. The JDT uses different keys for the IType and the binding of such a body, 
   so it cannot be found through its key."
  [^IType it]
  (let [parent (.getParent it)]
    (when (and (.isAnonymous it)
               (instance? IField parent)
               (.isEnumConstant ^IField parent))
      (when-let [declaration (itype-to-declaration (.getDeclaringType ^IField parent))]
        (some (fn [^EnumConstantDeclaration c]
                (when (= (.getElementName ^IField parent) (.getIdentifier (.getName c)))
                  (.getAnonymousClassDeclaration c)))
              (.enumConstants ^EnumDeclaration declaration))))))

(defn 
  itype-to-declaration 
  "Returns the ASTNode that declares the given IType."
  [^IType it]
  (when-let [icu (.getCompilationUnit it)] ;nil if itype came not from source
    (or 
      (icu-declaration-for-key icu (.getKey it))
      (enumconstant-itype-to-declaration it))))

(defn 
  imethod-to-declaration 
  "Returns the ASTNode that declares the given IMethod."
  [^IMethod it]
  (when-let [icu (.getCompilationUnit it)] ;nil if imethod came not from source
    (icu-declaration-for-key icu (.getKey it)))) 

  
(defn 
  binding-to-declaration
  "Returns the ASTNode that declares the given IBinding."
  [^IBinding b]
  (when-let [ije (.getJavaElement b)]
    (when-let [icu (.getCompilationUnit ^IJavaElement ije)]
      (icu-declaration-for-key icu (.getKey b)))))
   

; JDT Type Hierachy
; -----------------

(defn
  itype-type-hierarchy
  [^IType it]
  ;(.newTypeHierarchy it nil))
  (.getTypeHierarchy (ekekomodel/ekeko-model) it))
  
(defn 
  ^ITypeHierarchy 
   type-declaration-type-hierarchy
  [t]
  (-> t declaration-to-ielement itype-type-hierarchy))

(defn type-declaration-subtypes-itypes [^TypeDeclaration t]
  (let [h (type-declaration-type-hierarchy t)]
    (.getSubtypes h (.getType h))))

(defn type-declaration-subclasses-itypes 
  "Return the direct subtypes of a given type"
  [^TypeDeclaration t]
  (let [h (type-declaration-type-hierarchy t)]
    (.getSubclasses h (.getType h))))

(def type-declaration-allsubclasses-itypes
  "Return all subtypes (direct or indirect) of a given type"
  (memoize 
    (fn [^TypeDeclaration t]
     (let [h (type-declaration-type-hierarchy t)]
       (.getAllSubtypes h (.getType h))))))

(def type-declaration-allsuperitypes
  "Return all supertypes (direct or indirect) of a given type"
  (memoize 
    (fn [^TypeDeclaration t]
     (let [h (type-declaration-type-hierarchy t)]
       (.getAllSupertypes h (.getType h))))))

    
; JDT Call Graph
; --------------

(defn- declaration-bodydeclarations
  "Returns the body declarations of the ASTNode that declares a type: a class, interface,
   enum, record, annotation type or anonymous class. Empty for any other ASTNode."
  [declaration]
  (cond
    (instance? AbstractTypeDeclaration declaration)
    (.bodyDeclarations ^AbstractTypeDeclaration declaration)
    (instance? AnonymousClassDeclaration declaration)
    (.bodyDeclarations ^AnonymousClassDeclaration declaration)
    :else
    []))

(def method-ancestors-or-descendants
  (memoize ; TODO Clear this cache on project changes! Need to use the clojure/core.memoize funcs for this..
           (fn  
             [^MethodDeclaration m ancestors?]
             (let [mname (.getIdentifier (.getName m))
                   params (.parameters m)
                   paramcount (count params)]
               (mapcat
                 (fn [itype] 
                   (if-let [superclass (itype-to-declaration itype)]
                     (filter 
                       (fn [d]
                         (and (instance? MethodDeclaration d)
                              (not (.isConstructor ^MethodDeclaration d))
                              (= mname (.getIdentifier (.getName ^MethodDeclaration d)))
                              (let [ps (.parameters d)
                                    pcount (count ps)]
                                (and (= paramcount pcount)
                                     (loop [superps params
                                            subps ps]
                                       (or 
                                         (empty? superps)
                                         (when-let [^ITypeBinding t1 (-> (first superps) .getType .resolveBinding)]
                                           (when-let [^ITypeBinding t2 (-> (first subps) .getType .resolveBinding)]
                                             (and (.isEqualTo (.getErasure t1) (.getErasure t2))
                                                  (recur (rest superps)
                                                         (rest subps)))))))))))
                       (declaration-bodydeclarations superclass))
                     []))
                 (if ancestors?
                   (type-declaration-allsuperitypes (.getParent m))
                   (type-declaration-allsubclasses-itypes (.getParent m))))))))

(defn method-overriders
  [^MethodDeclaration m]
  (method-ancestors-or-descendants m false))
         
(defn method-ancestors
  [^MethodDeclaration m]
  (method-ancestors-or-descendants m true))

(def all-members
  ; Retrieve all members of a type, including inherited ones
  (memoize ; TODO Clear this cache on project changes! 
           (fn 
             [^TypeDeclaration cls]
             (let [h (type-declaration-type-hierarchy cls)
                   super-classes (.getAllSuperclasses h (.getType h))]
               (concat
                 (.bodyDeclarations cls)
                 (mapcat
                   (fn [itype]
                     (if-let [super-cls (itype-to-declaration itype)]
                       (.bodyDeclarations super-cls)))
                   super-classes))))))
   
(defn targets-of-constructor-invocation [n]
  (if-let [cb (.resolveConstructorBinding n)]
   (if-let [m (binding-to-declaration cb)]
     [m]
     [])
   []))

(defn targets-of-invocation [i]
  (if-let [mb (.resolveMethodBinding i)]
    (if-let [static-target (binding-to-declaration mb)]
      (if 
        (instance? MethodDeclaration static-target)
        (conj  (method-overriders static-target) static-target)
        [static-target]) ;AnnotationTypeMemberDeclaration
      [])
    []))

(defmulti invocation-targets class)
(defmethod invocation-targets MethodInvocation [i]
  (targets-of-invocation i))
(defmethod invocation-targets SuperMethodInvocation [i]
  (targets-of-invocation i))
(defmethod invocation-targets ClassInstanceCreation [n]
  (targets-of-constructor-invocation n))
(defmethod invocation-targets ConstructorInvocation [i]
  (targets-of-constructor-invocation i))
(defmethod invocation-targets SuperConstructorInvocation [i]
  (targets-of-constructor-invocation i))




 
