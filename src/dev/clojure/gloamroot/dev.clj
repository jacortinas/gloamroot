(ns gloamroot.dev
  "Development only. A REPL inside the running game: connect to localhost:7888."
  (:require [nrepl.server :as nrepl]
            [gloamroot.core :as core]
            [gloamroot.loader :as loader])
  (:import (net.minecraft.server MinecraftServer)))

(defonce server (atom nil))

(defmacro on-server
  "Run body on the server thread and return its value. World changes belong there."
  [& body]
  `(.join (.submit ^MinecraftServer @server ^java.util.function.Supplier
                   (reify java.util.function.Supplier (get [_#] ~@body)))))

(defn start! []
  (loader/on-server! #(reset! server %) #(reset! server nil))
  (try
    (let [{:keys [port]} (nrepl/start-server :bind "127.0.0.1" :port 7888)]
      (.info core/log "REPL listening on localhost:{}" port))
    (catch java.net.BindException _
      (.warn core/log "Port 7888 is taken, so this game has no REPL"))))
