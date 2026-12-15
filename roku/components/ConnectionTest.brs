sub init()
    m.top.functionName = "runTest"
end sub

sub runTest()
    targets = m.top.targets
    metrics = {}
    for each label in targets
        metrics[label] = {attempts:0,replies:0,totalMs:0}
    end for
    clock = createObject("roTimespan")
    clock.mark()
    for round = 0 to 11
        remaining = round*5000-clock.totalMilliseconds()
        if remaining > 0 then sleep(remaining)
        if clock.totalMilliseconds() >= 60000 then exit for
        port = createObject("roMessagePort")
        pending = {}
        for each label in targets
            transfer = createObject("roUrlTransfer")
            transfer.setMessagePort(port)
            transfer.setCertificatesFile("common:/certs/ca-bundle.crt")
            transfer.setUrl(targets[label]+"/")
            started = clock.totalMilliseconds()
            metrics[label].attempts++
            if transfer.asyncHead()
                pending[transfer.getIdentity().toStr()] = {label:label,transfer:transfer,started:started}
            end if
        end for
        deadline = round*5000+2500
        while pending.count() > 0
            remaining = deadline-clock.totalMilliseconds()
            if remaining <= 0 then exit while
            event = wait(remaining,port)
            if type(event) = "roUrlEvent"
                id = event.getSourceIdentity().toStr()
                if pending.doesExist(id)
                    entry = pending[id]
                    if event.getResponseCode() > 0
                        metrics[entry.label].replies++
                        metrics[entry.label].totalMs += clock.totalMilliseconds()-entry.started
                    end if
                    pending.delete(id)
                end if
            end if
        end while
        for each id in pending
            pending[id].transfer.asyncCancel()
        end for
        m.top.progress = {elapsed:int(clock.totalMilliseconds()/1000),metrics:metrics,done:false}
    end for
    remaining = 60000-clock.totalMilliseconds()
    if remaining > 0 then sleep(remaining)
    m.top.progress = {elapsed:60,metrics:metrics,done:true}
end sub
