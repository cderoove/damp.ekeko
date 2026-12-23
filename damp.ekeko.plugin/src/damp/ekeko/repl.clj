(ns
  ^{:doc "nREPL client behind the Ekeko REPL view (damp.ekeko.gui.REPLView).
          Plays the role that Counterclockwise's REPL view used to play."}
  damp.ekeko.repl
  (:require [nrepl.core :as nrepl]))

(defn- 
  open-client
  [port]
  (let [transport (nrepl/connect :host "127.0.0.1" :port port)]
    {:transport transport
     :client (nrepl/client transport Long/MAX_VALUE)}))

(defn
  connect
  "Opens a session on the Ekeko-hosted nREPL server listening on the given port."
  [port]
  (let [{:keys [transport client]} (open-client port)]
    {:port port
     :transport transport
     :client client
     :session (nrepl/new-session client)}))

(defn
  disconnect
  [{:keys [^java.io.Closeable transport]}]
  (.close transport))

(defn
  evaluate
  "Evaluates code (a string) in the session of the given connection.
   Calls (listener kind text) for everything the server sends back while the
   evaluation is running, where kind is one of \"value\", \"out\", \"err\",
   \"ns\" and \"status\". Returns once the evaluation has finished."
  [{:keys [client session]} code listener]
  (doseq [response (nrepl/message client {:op "eval" :code code :session session})]
    (doseq [kind [:out :err :value :ns]]
      (when-let [text (get response kind)]
        (listener (name kind) text)))
    (when (some #{"interrupted" "namespace-not-found" "unknown-session"} (:status response))
      (listener "status" (first (remove #{"done"} (:status response)))))))

(defn
  interrupt
  "Interrupts the evaluation that is running in the session of the given
   connection. Uses a connection of its own, as the other one is waiting."
  [{:keys [port session]}]
  (let [{:keys [^java.io.Closeable transport client]} (open-client port)]
    (with-open [_ transport]
      (dorun (take 1 (nrepl/message client {:op "interrupt" :session session}))))))
